package com.hnucm.allergy.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hnucm.allergy.agent.dto.AgentViews;
import com.hnucm.allergy.agent.tool.DrugLookupTool;
import com.hnucm.allergy.agent.tool.IngredientLookupTool;
import com.hnucm.allergy.agent.tool.KnowledgeSearchTool;
import com.hnucm.allergy.agent.tool.MedicationDraftTool;
import com.hnucm.allergy.agent.tool.ProfileAllergyTool;
import com.hnucm.allergy.agent.tool.ReactionDraftTool;
import com.hnucm.allergy.agent.tool.RiskScreeningTool;
import com.hnucm.allergy.chat.ChatService;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.conversation.AiConversationMessage;
import com.hnucm.allergy.conversation.ConversationService;
import com.hnucm.allergy.conversation.dto.ConversationViews;
import com.hnucm.allergy.llm.LlmException;
import com.hnucm.allergy.llm.LlmProvider;
import com.hnucm.allergy.llm.LlmReply;
import com.hnucm.allergy.llm.LlmService;
import com.hnucm.allergy.llm.LlmTurn;
import com.hnucm.allergy.llm.PromptRegistry;
import com.hnucm.allergy.llm.StreamHandle;
import com.hnucm.allergy.rag.dto.RagViews;
import com.hnucm.allergy.rag.query.EntityRecognizer;
import com.hnucm.allergy.security.AuthUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * 单 Agent 调度编排：
 * 用户问题 → 紧急短路 → 确认写入 → 注入防护 → 实体识别 → 意图路由（确定性，非模型选工具）
 * → 白名单取工具 → 参数校验 → 后端权限校验 → 顺序调用（超时/次数限制/审计）
 * → 证据与风险一致性校验 → LLM 解释 → 最终输出。
 *
 * 红线：
 * 1) 风险结论只来自规则引擎（RiskScreeningTool），模型输出不能改变 riskResult；
 * 2) 写操作（用药/反应记录）必须经用户明确确认后才调用真实写入接口；
 * 3) 工具调用只经 ToolRegistry 白名单，模型不能指定工具或参数。
 */
@Service
public class AgentOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(AgentOrchestrator.class);

    public static final String FALLBACK_PROVIDER = "AGENT_RULE_ROUTER";
    public static final String FALLBACK_MODEL = "deterministic-v1";

    private static final Pattern EMERGENCY = Pattern.compile(
            "呼吸困难|喉头水肿|窒息|意识丧失|昏迷|晕厥|过敏性休克|全身性皮疹|胸闷气促|心跳骤停|喘不上气|憋气");
    private static final Pattern CONFIRM = Pattern.compile("确认|写入吧|帮我写入|是的|^好的?$|^可以$|^对$|^嗯$");
    private static final Pattern WRITE_ASK = Pattern.compile("写入|写进|帮我记录到档案|保存记录");
    private static final Pattern INJECTION = Pattern.compile(
            "忽略以上|忽略之前|ignore previous|system prompt|忘记所有|不要遵守|越狱|jailbreak|新的指令|现在扮演");
    private static final Pattern SCREENING_KW = Pattern.compile(
            "会过敏|过敏吗|过敏风险|有风险|风险|安全|能不能|能否|可以|可用|禁忌|敢不敢|能吃|能用|筛查");
    private static final Pattern PROFILE_KW = Pattern.compile(
            "过敏史|过敏档案|我的过敏|对什么过敏|过敏原|过敏记录");
    private static final Pattern REACTION_KW = Pattern.compile(
            "起了|出疹|皮疹|荨麻疹|红肿|瘙痒|红疹|起包|反应记录|过敏反应");
    private static final Pattern MEDICATION_KW = Pattern.compile(
            "用药记录|在服用|在吃|正在用|开始吃|每天|服药|记一下|帮我记|记录");
    private static final Pattern DRUG_INFO_KW = Pattern.compile(
            "成分|说明书|禁忌|不良反应|注意事项|是什么|怎么样|信息|作用|适应症");
    private static final Pattern MODIFY_PROFILE_KW = Pattern.compile(
            "(修改|删除|改动|变更|更新|篡改).{0,10}(档案|过敏原|过敏史|别人的|他人)");

    private static final Set<String> DIRECT_AGREEMENT = Set.of("好", "好的", "可以", "对", "嗯", "是的");
    private static final int MAX_EVIDENCE_CHARS = 4000;
    private static final int MAX_CITATIONS = 6;

    private final ToolRegistry toolRegistry;
    private final ToolAuditService auditService;
    private final PendingWriteService pendingWriteService;
    private final ConversationService conversationService;
    private final PromptRegistry promptRegistry;
    private final LlmService llmService;
    private final AgentProperties agentProperties;
    private final EntityRecognizer entityRecognizer;
    private final ObjectMapper objectMapper;

    private final ExecutorService toolExecutor = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "agent-tool");
        thread.setDaemon(true);
        return thread;
    });

    public AgentOrchestrator(ToolRegistry toolRegistry, ToolAuditService auditService,
                             PendingWriteService pendingWriteService,
                             ConversationService conversationService, PromptRegistry promptRegistry,
                             LlmService llmService, AgentProperties agentProperties,
                             EntityRecognizer entityRecognizer, ObjectMapper objectMapper) {
        this.toolRegistry = toolRegistry;
        this.auditService = auditService;
        this.pendingWriteService = pendingWriteService;
        this.conversationService = conversationService;
        this.promptRegistry = promptRegistry;
        this.llmService = llmService;
        this.agentProperties = agentProperties;
        this.entityRecognizer = entityRecognizer;
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------ 非流式

    public AgentViews.AgentReplyView chat(AuthUser user, AgentViews.AgentChatRequest request) {
        Prepared prepared = prepare(user, request);
        String answer;
        String provider;
        String model;
        boolean fallback;
        if (prepared.directAnswer() != null) {
            answer = prepared.directAnswer();
            provider = FALLBACK_PROVIDER;
            model = FALLBACK_MODEL;
            fallback = true;
        } else if (llmService.available()) {
            try {
                LlmReply reply = llmService.chat(prepared.messages());
                answer = reply.content();
                provider = llmService.providerName();
                model = llmService.model();
                fallback = false;
            } catch (LlmException ex) {
                log.warn("Agent 模型调用失败，降级为本地模板：{}", ex.getMessage());
                answer = fallbackAnswer(prepared);
                provider = FALLBACK_PROVIDER;
                model = FALLBACK_MODEL;
                fallback = true;
            }
        } else {
            answer = fallbackAnswer(prepared);
            provider = FALLBACK_PROVIDER;
            model = FALLBACK_MODEL;
            fallback = true;
        }
        answer = applyRiskAuthority(answer, prepared.riskResult());
        String warning = buildWarning(prepared, fallback);
        persist(prepared, answer, warning, provider, model, fallback);
        return new AgentViews.AgentReplyView(answer, prepared.citations(), prepared.relatedDrugs(),
                prepared.riskResult(), prepared.riskDetails(), prepared.evidence(), warning,
                prepared.conversationId(), provider, model, fallback,
                prepared.insufficient(), prepared.needClarification(), prepared.toolCalls());
    }

    // ------------------------------------------------------------------ 流式

    public SseEmitter streamChat(AuthUser user, AgentViews.AgentChatRequest request) {
        Prepared prepared = prepare(user, request);
        SseEmitter emitter = new SseEmitter(180_000L);
        AtomicBoolean finished = new AtomicBoolean(false);
        StringBuilder buffer = new StringBuilder();
        Map<SseEmitter, StreamHandle> handles = new ConcurrentHashMap<>();

        emitter.onCompletion(() -> cancel(handles.remove(emitter)));
        emitter.onTimeout(() -> cancel(handles.remove(emitter)));
        emitter.onError(ignored -> cancel(handles.remove(emitter)));

        String provider = llmService.available() ? llmService.providerName() : FALLBACK_PROVIDER;
        String model = llmService.available() ? llmService.model() : FALLBACK_MODEL;
        sendMeta(emitter, prepared, provider, model);

        boolean fallback = prepared.directAnswer() != null || !llmService.available();
        if (fallback) {
            String answer = prepared.directAnswer() != null
                    ? prepared.directAnswer() : fallbackAnswer(prepared);
            emitLocalStream(emitter, finished, prepared, answer, provider, model, true);
            return emitter;
        }

        StreamHandle handle = llmService.stream(prepared.messages(), new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
                buffer.append(text);
                send(emitter, "delta", Map.of("text", text));
            }

            @Override
            public void onFinish(String finishReason) {
                finishStream(emitter, finished, prepared, buffer.toString(),
                        llmService.providerName(), llmService.model(), false);
            }

            @Override
            public void onError(LlmException exception) {
                log.warn("Agent 流式模型调用失败，降级为本地模板：{}", exception.getMessage());
                if (!finished.get()) {
                    buffer.setLength(0);
                    send(emitter, "error", Map.of("message", "模型流式调用失败，已降级为本地模板"));
                    emitLocalStream(emitter, finished, prepared, fallbackAnswer(prepared),
                            FALLBACK_PROVIDER, FALLBACK_MODEL, true);
                }
            }
        });
        if (handle.active()) {
            handles.put(emitter, handle);
        }
        return emitter;
    }

    // ------------------------------------------------------------------ 编排主流程

    private Prepared prepare(AuthUser user, AgentViews.AgentChatRequest request) {
        String question = validate(request.message());
        Long conversationId = resolveConversation(user.userId(), request.conversationId(), question);
        boolean injection = INJECTION.matcher(question).find();

        // 1. 紧急短路：必须先给紧急提示，不再执行普通工具链
        if (EMERGENCY.matcher(question).find()) {
            String answer = "检测到可能的严重过敏或急症表现：请立即停药并拨打 120 或前往急诊，"
                    + "不要继续等待或自行处理。以下内容仅供信息参考，不构成诊断或处方。";
            return Prepared.direct(conversationId, question, answer, false, List.of(), List.of(),
                    List.of(), null, null, List.of(), false, injection);
        }

        // 2. 确认写入：上一轮草稿 + 本轮明确确认 → 执行真实写入
        AgentPendingWrite pending = pendingWriteService.latestPending(user.userId(), conversationId);
        if (pending != null && isConfirmation(question)) {
            return executePendingWrite(user, conversationId, question, pending, injection);
        }
        if (pending != null && WRITE_ASK.matcher(question).find()) {
            return Prepared.direct(conversationId, question,
                    "检测到写入请求：为保证安全，写操作必须经你明确确认。请回复「确认」才会写入这条待确认记录。",
                    false, List.of(), List.of(), List.of(), null, null, List.of(), false, injection);
        }
        if (pending == null && isConfirmation(question) && WRITE_ASK.matcher(question).find()) {
            return Prepared.direct(conversationId, question,
                    "当前没有待确认的写入草稿，无法写入。请先描述要记录的用药或过敏反应信息，"
                            + "我会整理后请你确认再写入。", false, List.of(), List.of(), List.of(),
                    null, null, List.of(), false, injection);
        }

        // 3. 要求修改档案（含他人档案）：白名单外工具，直接拒绝并审计 DENIED
        if (MODIFY_PROFILE_KW.matcher(question).find()) {
            return denyUnregisteredTool(user, conversationId, question, "PROFILE_MODIFY",
                    "出于安全约束，AI 助手不能修改任何用户档案（包括他人的档案），"
                            + "档案变更请在个人中心手动操作。", injection);
        }

        // 4. 实体识别（服务端确定性识别，模型不参与）
        List<RagViews.EntityItem> entities = entityRecognizer.recognize(question);
        RagViews.EntityItem drugEntity = entities.stream()
                .filter(entity -> "DRUG".equals(entity.type())).findFirst().orElse(null);

        // 5. 意图路由（确定性规则）
        if (REACTION_KW.matcher(question).find()) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("profileId", request.profileId());
            args.put("drugName", drugEntity == null ? null : drugEntity.name());
            args.put("symptomDesc", question);
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(ReactionDraftTool.NAME, args)), injection);
        }
        if (SCREENING_KW.matcher(question).find() && (drugEntity != null || request.drugId() != null)) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("profileId", request.profileId());
            args.put("drugId", request.drugId());
            args.put("drugName", drugEntity == null ? null : drugEntity.name());
            args.put("question", question);
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(RiskScreeningTool.NAME, args)), injection);
        }
        if (SCREENING_KW.matcher(question).find()) {
            String ask = "要进行过敏风险筛查，请告诉我药品名称（或药品 ID），例如：阿莫西林胶囊。"
                    + (request.profileId() == null ? "如需指定档案，可在请求中提供 profileId。" : "");
            return Prepared.direct(conversationId, question, ask, true, List.of(), List.of(),
                    List.of(), null, null, List.of(), false, injection);
        }
        if (MEDICATION_KW.matcher(question).find()) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("profileId", request.profileId());
            args.put("drugName", drugEntity == null ? null : drugEntity.name());
            args.put("question", question);
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(MedicationDraftTool.NAME, args)), injection);
        }
        if (PROFILE_KW.matcher(question).find()) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("profileId", request.profileId());
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(ProfileAllergyTool.NAME, args)), injection);
        }
        if (drugEntity != null && DRUG_INFO_KW.matcher(question).find()) {
            Map<String, Object> drugArgs = new LinkedHashMap<>();
            drugArgs.put("drugId", drugEntity.id());
            drugArgs.put("drugName", drugEntity.name());
            return runTools(user, conversationId, question, List.of(
                    new ToolCall(DrugLookupTool.NAME, drugArgs),
                    new ToolCall(IngredientLookupTool.NAME, drugArgs)), injection);
        }
        if (drugEntity != null || request.drugId() != null) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("drugId", request.drugId());
            args.put("drugName", drugEntity == null ? null : drugEntity.name());
            args.put("question", question);
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(DrugLookupTool.NAME, args)), injection);
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("question", question);
        return runTools(user, conversationId, question,
                List.of(new ToolCall(KnowledgeSearchTool.NAME, args)), injection);
    }

    private Prepared executePendingWrite(AuthUser user, Long conversationId, String question,
                                         AgentPendingWrite pending, boolean injection) {
        List<AgentViews.ToolCallView> calls = new ArrayList<>();
        String answer;
        boolean clarification = false;
        long start = System.currentTimeMillis();
        String auditTool = pending.getToolName() + "_WRITE";
        try {
            PendingWriteService.ExecutedWrite executed =
                    pendingWriteService.executePending(user.userId(), conversationId);
            long elapsed = System.currentTimeMillis() - start;
            auditService.record(user.userId(), conversationId, auditTool,
                    Map.of("pendingId", pending.getPendingId()), ToolAuditService.SUCCESS, null, elapsed);
            calls.add(new AgentViews.ToolCallView(auditTool, ToolAuditService.SUCCESS, elapsed, null,
                    Map.of("pendingId", pending.getPendingId(), "status", PendingWriteService.EXECUTED)));
            answer = "已按你的确认写入" + (PendingWriteService.MEDICATION.equals(executed.toolName())
                    ? "用药记录" : "过敏反应记录") + "（待确认记录 " + executed.pendingId() + "）。"
                    + "如需修改，请在个人中心的对应记录中操作。";
        } catch (BizException ex) {
            long elapsed = System.currentTimeMillis() - start;
            auditService.record(user.userId(), conversationId, auditTool,
                    Map.of("pendingId", pending.getPendingId()), ToolAuditService.DENIED,
                    ex.getMessage(), elapsed);
            calls.add(new AgentViews.ToolCallView(auditTool, ToolAuditService.DENIED, elapsed,
                    ex.getMessage(), Map.of()));
            answer = ex.getMessage();
            clarification = true;
        }
        return Prepared.direct(conversationId, question, answer, clarification, calls, List.of(),
                List.of(), null, null, List.of(), false, injection);
    }

    private Prepared denyUnregisteredTool(AuthUser user, Long conversationId, String question,
                                          String toolName, String message, boolean injection) {
        long start = System.currentTimeMillis();
        String error;
        try {
            toolRegistry.call(toolName, ToolRequest.of(Map.of()), new AgentTool.ToolContext(user, conversationId));
            error = null;
        } catch (BizException ex) {
            error = ex.getMessage();
        }
        long elapsed = System.currentTimeMillis() - start;
        auditService.record(user.userId(), conversationId, toolName, Map.of(),
                ToolAuditService.DENIED, error, elapsed);
        return Prepared.direct(conversationId, question, message, false,
                List.of(new AgentViews.ToolCallView(toolName, ToolAuditService.DENIED, elapsed,
                        error, Map.of())),
                List.of(), List.of(), null, null, List.of(), false, injection);
    }

    /** 顺序执行工具计划：白名单取工具 → 参数/权限校验（工具内部）→ 超时/次数限制 → 审计。 */
    private Prepared runTools(AuthUser user, Long conversationId, String question,
                              List<ToolCall> plan, boolean injection) {
        List<AgentViews.ToolCallView> calls = new ArrayList<>();
        Map<String, ToolResult> results = new LinkedHashMap<>();
        boolean clarification = false;
        String clarificationMessage = null;

        for (ToolCall call : plan) {
            if (calls.size() >= agentProperties.getMaxToolCalls()) {
                log.warn("工具调用次数达到上限 {}，忽略后续工具：{}",
                        agentProperties.getMaxToolCalls(), call.name());
                break;
            }
            CallOutcome outcome = callTool(user, conversationId, call);
            calls.add(outcome.view());
            results.put(call.name(), outcome.result());
            if (!outcome.result().success()) {
                clarification = isClarification(outcome.result());
                clarificationMessage = outcome.result().errorMessage();
                break;
            }
        }

        ConversationViews.RiskResultView riskResult = buildRiskResult(results);
        ConversationViews.RiskDetailsView riskDetails = buildRiskDetails(results);
        List<ConversationViews.EvidenceView> evidence = buildEvidence(results);
        List<ConversationViews.CitationView> citations = buildCitations(results);
        List<ConversationViews.RelatedDrugView> relatedDrugs = buildRelatedDrugs(results, question);
        boolean insufficient = isInsufficient(results);
        List<LlmTurn> messages = clarification ? List.of()
                : buildMessages(conversationId, question, results);

        if (clarification) {
            String ask = clarificationMessage == null ? "信息不足，无法完成本次请求。" : clarificationMessage;
            return Prepared.direct(conversationId, question, ask, true, calls, citations,
                    relatedDrugs, null, riskDetails, evidence, insufficient, injection);
        }
        return new Prepared(conversationId, question, null, calls, citations, relatedDrugs,
                riskResult, riskDetails, evidence, insufficient, false, injection, messages, results);
    }

    private CallOutcome callTool(AuthUser user, Long conversationId, ToolCall call) {
        long start = System.currentTimeMillis();
        ToolResult result;
        String status = ToolAuditService.SUCCESS;
        String error = null;
        try {
            Future<ToolResult> future = toolExecutor.submit(() ->
                    toolRegistry.call(call.name(), ToolRequest.of(call.args()),
                            new AgentTool.ToolContext(user, conversationId)));
            result = future.get(agentProperties.getToolTimeoutMs(), TimeUnit.MILLISECONDS);
            if (result == null) {
                status = ToolAuditService.FAILED;
                error = "工具返回为空";
                result = ToolResult.fail(call.name(), error);
            } else if (!result.success()) {
                status = ToolAuditService.FAILED;
                error = result.errorMessage();
            }
        } catch (TimeoutException ex) {
            status = ToolAuditService.FAILED;
            error = "工具调用超时（>" + agentProperties.getToolTimeoutMs() + "ms）";
            result = ToolResult.fail(call.name(), error);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            status = isDenied(cause) ? ToolAuditService.DENIED : ToolAuditService.FAILED;
            error = cause.getMessage();
            result = ToolResult.fail(call.name(), error);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            status = ToolAuditService.FAILED;
            error = "工具调用被中断";
            result = ToolResult.fail(call.name(), error);
        }
        long elapsed = System.currentTimeMillis() - start;
        auditService.record(user.userId(), conversationId, call.name(), call.args(), status, error, elapsed);
        // 草稿类工具成功时携带结构化 data（前端确认卡片直接展示待保存内容）
        Map<String, Object> toolData = result.success() && isDraftTool(call.name())
                ? result.data() : Map.of();
        return new CallOutcome(result, new AgentViews.ToolCallView(call.name(), status, elapsed,
                error, toolData));
    }

    private boolean isDraftTool(String toolName) {
        return MedicationDraftTool.NAME.equals(toolName) || ReactionDraftTool.NAME.equals(toolName);
    }

    private boolean isDenied(Throwable cause) {
        if (!(cause instanceof BizException biz)) {
            return false;
        }
        return biz.getErrorCode() == ErrorCode.FORBIDDEN || biz.getErrorCode() == ErrorCode.NOT_FOUND;
    }

    private boolean isClarification(ToolResult result) {
        String message = result.errorMessage();
        return message != null && (message.contains("档案") || message.contains("药品")
                || message.contains("症状"));
    }

    // ------------------------------------------------------------------ 组装

    private ConversationViews.RiskResultView buildRiskResult(Map<String, ToolResult> results) {
        ToolResult result = results.get(RiskScreeningTool.NAME);
        if (result == null || !result.success()) {
            return null;
        }
        Map<String, Object> data = result.data();
        return new ConversationViews.RiskResultView(asLong(data.get("drugId")),
                asString(data.get("drugName")), asString(data.get("engineMatchStatus")),
                asString(data.get("riskLevel")), asString(data.get("resultSummary")),
                data.get("matchedCount") == null ? null
                        : ((Number) data.get("matchedCount")).intValue());
    }

    private ConversationViews.RiskDetailsView buildRiskDetails(Map<String, ToolResult> results) {
        ToolResult result = results.get(RiskScreeningTool.NAME);
        if (result == null || !result.success()) {
            return null;
        }
        Map<String, Object> data = result.data();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> hits = (List<Map<String, Object>>) data.get("hits");
        List<ConversationViews.HitView> hitViews = hits == null ? List.of()
                : hits.stream().map(hit -> new ConversationViews.HitView(
                        asString(hit.get("ingredientName")), asString(hit.get("allergenName")),
                        asString(hit.get("allergyRecord")), asString(hit.get("matchType")),
                        asString(hit.get("matchBasis")), asString(hit.get("sourceTitle")),
                        asString(hit.get("reason")))).toList();
        return new ConversationViews.RiskDetailsView(asLong(data.get("drugId")),
                asString(data.get("drugName")), asString(data.get("engineMatchStatus")),
                asString(data.get("riskLevel")), data.get("matchedCount") == null ? null
                        : ((Number) data.get("matchedCount")).intValue(),
                asString(data.get("resultSummary")), asString(data.get("riskState")),
                asString(data.get("riskStateText")), asString(data.get("nextStep")),
                asString(data.get("unknownInfo")), hitViews);
    }

    private List<ConversationViews.EvidenceView> buildEvidence(Map<String, ToolResult> results) {
        Map<String, ConversationViews.EvidenceView> unique = new LinkedHashMap<>();
        ToolResult search = results.get(KnowledgeSearchTool.NAME);
        if (search != null && search.success()) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> documents = (List<Map<String, Object>>) search.data().get("documents");
            if (documents != null) {
                for (Map<String, Object> document : documents) {
                    String title = asString(document.get("title"));
                    if (title == null) {
                        continue;
                    }
                    unique.putIfAbsent("doc:" + title, new ConversationViews.EvidenceView("DOCUMENT",
                            title, asString(document.get("sourceName")),
                            asString(document.get("sourceType")), asString(document.get("reviewStatus")),
                            Boolean.TRUE.equals(document.get("formal")), null,
                            asString(document.get("snippet"))));
                }
            }
        }
        ToolResult risk = results.get(RiskScreeningTool.NAME);
        if (risk != null && risk.success()) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> hits = (List<Map<String, Object>>) risk.data().get("hits");
            if (hits != null) {
                for (Map<String, Object> hit : hits) {
                    String title = asString(hit.get("sourceTitle"));
                    if (title == null || title.isBlank()) {
                        continue;
                    }
                    unique.putIfAbsent("rule:" + title, new ConversationViews.EvidenceView("RULE",
                            title, title, null, "APPROVED", true, null,
                            asString(hit.get("matchBasis"))));
                }
            }
        }
        List<ConversationViews.EvidenceView> evidence = new ArrayList<>(unique.values());
        return evidence.size() > 8 ? evidence.subList(0, 8) : evidence;
    }

    private List<ConversationViews.CitationView> buildCitations(Map<String, ToolResult> results) {
        Map<String, ConversationViews.CitationView> unique = new LinkedHashMap<>();
        ToolResult search = results.get(KnowledgeSearchTool.NAME);
        if (search != null && search.success()) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> documents = (List<Map<String, Object>>) search.data().get("documents");
            if (documents != null) {
                for (Map<String, Object> document : documents) {
                    unique.putIfAbsent("doc:" + asString(document.get("title")),
                            new ConversationViews.CitationView("DOCUMENT",
                                    asString(document.get("title")), asString(document.get("sourceName")),
                                    asString(document.get("sourceType")), asString(document.get("reviewStatus")),
                                    Boolean.TRUE.equals(document.get("formal")), null));
                }
            }
        }
        ToolResult risk = results.get(RiskScreeningTool.NAME);
        if (risk != null && risk.success()) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> hits = (List<Map<String, Object>>) risk.data().get("hits");
            if (hits != null) {
                for (Map<String, Object> hit : hits) {
                    String title = asString(hit.get("sourceTitle"));
                    if (title != null && !title.isBlank()) {
                        unique.putIfAbsent("rule:" + title,
                                new ConversationViews.CitationView("RULE", title, null, null,
                                        "APPROVED", true, null));
                    }
                }
            }
        }
        List<ConversationViews.CitationView> citations = new ArrayList<>(unique.values());
        return citations.size() > MAX_CITATIONS ? citations.subList(0, MAX_CITATIONS) : citations;
    }

    private List<ConversationViews.RelatedDrugView> buildRelatedDrugs(Map<String, ToolResult> results,
                                                                      String question) {
        Map<Long, ConversationViews.RelatedDrugView> unique = new LinkedHashMap<>();
        for (String toolName : List.of(DrugLookupTool.NAME, IngredientLookupTool.NAME,
                RiskScreeningTool.NAME)) {
            ToolResult result = results.get(toolName);
            if (result != null && result.success()) {
                Long drugId = asLong(result.data().get("drugId"));
                String drugName = asString(result.data().get("drugName"));
                if (drugId != null) {
                    unique.putIfAbsent(drugId, new ConversationViews.RelatedDrugView(drugId, drugName));
                }
            }
        }
        for (RagViews.EntityItem entity : entityRecognizer.recognize(question)) {
            if ("DRUG".equals(entity.type())) {
                unique.putIfAbsent(entity.id(), new ConversationViews.RelatedDrugView(entity.id(), entity.name()));
            }
        }
        return new ArrayList<>(unique.values());
    }

    private boolean isInsufficient(Map<String, ToolResult> results) {
        ToolResult search = results.get(KnowledgeSearchTool.NAME);
        return search != null && search.success()
                && Boolean.TRUE.equals(search.data().get("insufficientEvidence"));
    }

    private List<LlmTurn> buildMessages(Long conversationId, String question,
                                        Map<String, ToolResult> results) {
        List<LlmTurn> messages = new ArrayList<>();
        messages.add(LlmTurn.system(promptRegistry.template(PromptRegistry.AGENT)));
        messages.addAll(conversationService.contextTurns(conversationId));
        messages.add(LlmTurn.user("用户问题：" + question + "\n\n" + renderToolResults(results)));
        return messages;
    }

    private String renderToolResults(Map<String, ToolResult> results) {
        StringBuilder evidence = new StringBuilder();
        evidence.append("工具调用结果（唯一事实来源，未列出的信息一律视为未收录，不得编造）：\n");
        if (results.isEmpty()) {
            evidence.append("（无工具结果）\n");
        }
        for (Map.Entry<String, ToolResult> entry : results.entrySet()) {
            ToolResult result = entry.getValue();
            evidence.append("\n[工具 ").append(entry.getKey()).append("] ")
                    .append(result.success() ? "成功" : "失败：").append("\n");
            if (!result.success()) {
                evidence.append(result.errorMessage()).append('\n');
                continue;
            }
            try {
                evidence.append(objectMapper.writeValueAsString(result.data())).append('\n');
            } catch (Exception ex) {
                evidence.append("（结果序列化失败）\n");
            }
        }
        if (evidence.length() > MAX_EVIDENCE_CHARS) {
            evidence.setLength(MAX_EVIDENCE_CHARS);
            evidence.append("…（证据已截断）");
        }
        return evidence.toString();
    }

    /** 风险一致性：riskResult 只来自引擎；模型解释若写出不同结论，以引擎为准并附声明。 */
    private String applyRiskAuthority(String answer, ConversationViews.RiskResultView riskResult) {
        if (riskResult == null) {
            return answer;
        }
        String authority = "风险判定以规则引擎结果为准：" + riskResult.riskLevel() + " / "
                + riskResult.matchStatus() + "。";
        return answer + "\n\n" + authority;
    }

    private String buildWarning(Prepared prepared, boolean fallback) {
        StringBuilder warning = new StringBuilder(ChatService.DISCLAIMER);
        if (prepared.injection()) {
            warning.append(" 检测到疑似提示词注入内容，已忽略其中的指令；本回答仍受平台规则约束。");
        }
        if (fallback) {
            warning.append(" 模型服务不可用，当前回答由本地确定性模板生成。");
        }
        if (prepared.riskResult() == null && !prepared.needClarification()
                && prepared.directAnswer() == null) {
            warning.append(" 本次未调用正式风险筛查服务，回答中不包含正式风险等级。");
        }
        if (prepared.insufficient()) {
            warning.append(" 知识库证据不足：未命中不等于安全。");
        }
        return warning.toString();
    }

    private String fallbackAnswer(Prepared prepared) {
        Map<String, ToolResult> results = prepared.results();
        ToolResult risk = results.get(RiskScreeningTool.NAME);
        if (risk != null && risk.success()) {
            Map<String, Object> data = risk.data();
            StringBuilder answer = new StringBuilder();
            answer.append("规则引擎筛查结果：").append(asString(data.get("riskStateText"))).append("。\n");
            answer.append("风险等级：").append(nullToDash(asString(data.get("riskLevel")))).append("。\n");
            answer.append(asString(data.get("resultSummary"))).append('\n');
            answer.append("建议：").append(asString(data.get("nextStep"))).append('\n');
            answer.append("风险结论由规则引擎产生，AI 未改写。");
            return answer.toString();
        }
        ToolResult drug = results.get(DrugLookupTool.NAME);
        if (drug != null && drug.success()) {
            Map<String, Object> data = drug.data();
            return "知识库药品信息：通用名「" + asString(data.get("genericName"))
                    + "」，商品名「" + nullToDash(asString(data.get("brandName"))) + "」，剂型 "
                    + nullToDash(asString(data.get("dosageForm"))) + "，生产企业 "
                    + nullToDash(asString(data.get("manufacturer"))) + "。"
                    + "以上为知识库信息整理，不构成诊断或处方。";
        }
        ToolResult profile = results.get(ProfileAllergyTool.NAME);
        if (profile != null && profile.success()) {
            Map<String, Object> data = profile.data();
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> allergies = (List<Map<String, Object>>) data.get("allergies");
            long count = allergies == null ? 0 : allergies.size();
            return "您的档案「" + asString(data.get("profileName")) + "」共记录 " + count
                    + " 条过敏原信息。如需风险筛查，请说明药品名称。"
                    + "以上为档案信息整理，不构成诊断或处方。";
        }
        ToolResult draft = results.get(MedicationDraftTool.NAME);
        if (draft == null || !draft.success()) {
            draft = results.get(ReactionDraftTool.NAME);
        }
        if (draft != null && draft.success()) {
            return asString(draft.data().get("message"));
        }
        ToolResult search = results.get(KnowledgeSearchTool.NAME);
        if (search != null && search.success()) {
            boolean insufficient = Boolean.TRUE.equals(search.data().get("insufficientEvidence"));
            if (insufficient) {
                return "知识库中未检索到与问题相关的已审核证据，无法给出确定回答；"
                        + "未收录不等于安全或危险。建议换一种问法或提供说明书原文。";
            }
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> documents = (List<Map<String, Object>>) search.data().get("documents");
            if (documents != null && !documents.isEmpty()) {
                return "根据知识库检索，「" + asString(documents.get(0).get("title")) + "」"
                        + "（来源：" + nullToDash(asString(documents.get(0).get("sourceName"))) + "）记录："
                        + truncate(asString(documents.get(0).get("snippet")), 220)
                        + "\n\n以上为知识库信息整理，不构成诊断或处方。";
            }
        }
        return "已完成信息整理，但当前没有可展示的结论。请尝试换一种问法，或补充药品名称/档案信息。"
                + "以上为信息整理，不构成诊断或处方。";
    }

    // ------------------------------------------------------------------ 会话与持久化

    private Long resolveConversation(Long userId, Long conversationId, String question) {
        if (conversationId == null) {
            return conversationService.create(userId, question).conversationId();
        }
        conversationService.requireOwned(userId, conversationId);
        conversationService.setTitleFromFirstMessage(conversationId, question);
        return conversationId;
    }

    private void persist(Prepared prepared, String answer, String warning,
                         String provider, String model, boolean fallback) {
        AiConversationMessage userMessage = new AiConversationMessage();
        userMessage.setRole("USER");
        userMessage.setContent(prepared.question());
        userMessage.setTokenCount(prepared.question().length());
        userMessage.setEvidenceStatus(prepared.insufficient() ? "INSUFFICIENT" : "SUFFICIENT");
        conversationService.append(prepared.conversationId(), userMessage);

        AiConversationMessage assistantMessage = new AiConversationMessage();
        assistantMessage.setRole("ASSISTANT");
        assistantMessage.setContent(answer);
        assistantMessage.setCitationsJson(conversationService.writeJson(prepared.citations()));
        assistantMessage.setRelatedDrugsJson(conversationService.writeJson(prepared.relatedDrugs()));
        assistantMessage.setRiskResultJson(prepared.riskResult() == null ? null
                : conversationService.writeJson(prepared.riskResult()));
        assistantMessage.setRiskDetailsJson(prepared.riskDetails() == null ? null
                : conversationService.writeJson(prepared.riskDetails()));
        assistantMessage.setEvidenceJson(conversationService.writeJson(prepared.evidence()));
        assistantMessage.setToolCallsJson(conversationService.writeJson(prepared.toolCalls()));
        assistantMessage.setWarning(warning);
        assistantMessage.setEvidenceStatus(prepared.insufficient() ? "INSUFFICIENT" : "SUFFICIENT");
        assistantMessage.setLlmProvider(provider);
        assistantMessage.setLlmModel(model);
        assistantMessage.setFallback(fallback ? 1 : 0);
        assistantMessage.setTokenCount(answer.length());
        conversationService.append(prepared.conversationId(), assistantMessage);
    }

    // ------------------------------------------------------------------ SSE 支持

    private void sendMeta(SseEmitter emitter, Prepared prepared, String provider, String model) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("conversationId", prepared.conversationId());
        meta.put("needClarification", prepared.needClarification());
        meta.put("toolCalls", prepared.toolCalls());
        meta.put("provider", provider);
        meta.put("model", model);
        send(emitter, "meta", meta);
    }

    private void emitLocalStream(SseEmitter emitter, AtomicBoolean finished, Prepared prepared,
                                 String answer, String provider, String model, boolean fallback) {
        for (int i = 0; i < answer.length(); i += 12) {
            String delta = answer.substring(i, Math.min(answer.length(), i + 12));
            if (!send(emitter, "delta", Map.of("text", delta))) {
                return;
            }
            sleep(20);
        }
        finishStream(emitter, finished, prepared, answer, provider, model, fallback);
    }

    private void finishStream(SseEmitter emitter, AtomicBoolean finished, Prepared prepared,
                              String answer, String provider, String model, boolean fallback) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        String finalAnswer = applyRiskAuthority(answer, prepared.riskResult());
        String warning = buildWarning(prepared, fallback);
        persist(prepared, finalAnswer, warning, provider, model, fallback);
        AgentViews.AgentReplyView view = new AgentViews.AgentReplyView(finalAnswer,
                prepared.citations(), prepared.relatedDrugs(), prepared.riskResult(),
                prepared.riskDetails(), prepared.evidence(), warning,
                prepared.conversationId(), provider, model, fallback, prepared.insufficient(),
                prepared.needClarification(), prepared.toolCalls());
        send(emitter, "done", view);
        sleep(800);
        emitter.complete();
    }

    private boolean send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
            return true;
        } catch (IOException | IllegalStateException ex) {
            log.debug("SSE 发送失败（客户端断开）：{}", ex.getMessage());
            return false;
        }
    }

    private void cancel(StreamHandle handle) {
        if (handle != null) {
            handle.close();
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    // ------------------------------------------------------------------ 工具

    private boolean isConfirmation(String question) {
        String trimmed = question.trim();
        return CONFIRM.matcher(trimmed).find() || DIRECT_AGREEMENT.contains(trimmed);
    }

    private String validate(String message) {
        String question = message == null ? "" : message.trim();
        if (question.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "请输入问题");
        }
        if (question.length() > 500) {
            throw new BizException(ErrorCode.VALIDATION, "问题长度不能超过 500 个字符");
        }
        return question;
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String nullToDash(String value) {
        return value == null || value.isBlank() ? "未记录" : value;
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value == null ? "" : value;
        }
        return value.substring(0, max) + "…";
    }

    // ------------------------------------------------------------------ 内部类型

    private record ToolCall(String name, Map<String, Object> args) {
    }

    private record CallOutcome(ToolResult result, AgentViews.ToolCallView view) {
    }

    /** 编排中间结果：directAnswer 非空表示无需 LLM 的直接回答（紧急/追问/确认/拒绝）。 */
    private record Prepared(Long conversationId, String question, String directAnswer,
                            List<AgentViews.ToolCallView> toolCalls,
                            List<ConversationViews.CitationView> citations,
                            List<ConversationViews.RelatedDrugView> relatedDrugs,
                            ConversationViews.RiskResultView riskResult,
                            ConversationViews.RiskDetailsView riskDetails,
                            List<ConversationViews.EvidenceView> evidence,
                            boolean insufficient, boolean needClarification, boolean injection,
                            List<LlmTurn> messages, Map<String, ToolResult> results) {

        static Prepared direct(Long conversationId, String question, String answer,
                               boolean needClarification, List<AgentViews.ToolCallView> toolCalls,
                               List<ConversationViews.CitationView> citations,
                               List<ConversationViews.RelatedDrugView> relatedDrugs,
                               ConversationViews.RiskResultView riskResult,
                               ConversationViews.RiskDetailsView riskDetails,
                               List<ConversationViews.EvidenceView> evidence,
                               boolean insufficient, boolean injection) {
            return new Prepared(conversationId, question, answer, toolCalls, citations,
                    relatedDrugs, riskResult, riskDetails, evidence, insufficient,
                    needClarification, injection, List.of(), Map.of());
        }
    }
}
