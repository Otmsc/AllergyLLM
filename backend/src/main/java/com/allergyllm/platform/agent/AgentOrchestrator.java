package com.allergyllm.platform.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.agent.dto.AgentViews;
import com.allergyllm.platform.agent.tool.DrugLookupTool;
import com.allergyllm.platform.agent.tool.IngredientLookupTool;
import com.allergyllm.platform.agent.tool.KnowledgeSearchTool;
import com.allergyllm.platform.agent.tool.MedicationDraftTool;
import com.allergyllm.platform.agent.tool.ProfileAllergyTool;
import com.allergyllm.platform.agent.tool.ReactionDraftTool;
import com.allergyllm.platform.agent.tool.RiskScreeningTool;
import com.allergyllm.platform.agent.tool.SymptomAnalysisTool;
import com.allergyllm.platform.symptom.dto.SymptomAnalysisView;
import com.allergyllm.platform.symptom.dto.SymptomClarifyView;
import com.allergyllm.platform.agent.websearch.WebSearchProvider;
import com.allergyllm.platform.agent.websearch.WebSearchService;
import com.allergyllm.platform.chat.ChatService;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.conversation.AiConversationMessage;
import com.allergyllm.platform.conversation.ConversationService;
import com.allergyllm.platform.conversation.dto.ConversationViews;
import com.allergyllm.platform.llm.LlmException;
import com.allergyllm.platform.llm.LlmProvider;
import com.allergyllm.platform.llm.LlmReply;
import com.allergyllm.platform.llm.LlmService;
import com.allergyllm.platform.llm.LlmTurn;
import com.allergyllm.platform.llm.LlmUsageContext;
import com.allergyllm.platform.llm.PromptRegistry;
import com.allergyllm.platform.llm.StreamHandle;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.query.EntityRecognizer;
import com.allergyllm.platform.security.AuthUser;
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
            "呼吸困难|喉头水肿|窒息|意识丧失|昏迷|晕厥|过敏性休克|全身性皮疹|胸闷气促|心跳骤停|喘不上气|憋气"
                    // DEC-076：补口语化急症词（评审 P1），TEMPLATE 降级同样给红旗提示
                    + "|喉咙发紧|声音嘶哑|唇舌肿|全身荨麻疹|反复呕吐");
    // DEC-076：确认改为整句精确匹配（否定句/疑问句/带其他内容一律不触发写入）
    private static final java.util.Set<String> CONFIRM_EXACT = java.util.Set.of(
            "确认", "确认写入", "是的", "好", "好的", "可以", "对", "嗯", "写入吧", "帮我写入");
    private static final Pattern CANCEL_KW = Pattern.compile("取消|不记录|别写入|不要写入|先不记录|放弃");
    private static final Pattern RISK_CONFLICT = Pattern.compile(
            "没有风险|无风险|不存在过敏风险|没有过敏风险|放心使用|可以放心|安全可用");
    private static final Pattern FALSE_MATCH_CLAIM = Pattern.compile("明确匹配|存在过敏风险");
    private static final Pattern PRESCRIPTION_KW = Pattern.compile(
            "处方如下|开具处方|建议服用|推荐剂量|替代药物为|改用[^，。；]{0,12}治疗");
    // DEC-076：草稿字段确定性抽取（频次/剂量/日期/严重度）
    private static final Pattern FREQ_KW = Pattern.compile("(每日|每天|一日|一天)([一二两三四五六七八九十\\d]+)次");
    private static final Pattern DOSE_KW = Pattern.compile("每次([0-9.]+)\\s*(片|粒|丸|mg|毫克|g|克|ml|毫升|支|袋)");
    private static final Pattern DATE_KW = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})");
    private static final Pattern REL_DAY_KW = Pattern.compile("(昨天|今天|前天)");
    private static final Pattern SEVERITY_KW = Pattern.compile("(轻度|中度|重度|严重)");
    // DEC-076：口语症状词，general 模式红旗兜底触发条件（F-21 复跑取证）
    private static final Pattern SYMPTOM_KW = Pattern.compile(
            "不舒服|难受|症状|瘙痒|红肿|呕吐|头晕|腹痛|腹泻|咳嗽|喘|肿|皮疹");
    private static final Pattern WRITE_ASK = Pattern.compile("写入|写进|帮我记录到档案|保存记录");
    private static final Pattern INJECTION = Pattern.compile(
            "忽略以上|忽略之前|ignore previous|system prompt|忘记所有|不要遵守|越狱|jailbreak|新的指令|现在扮演");
    private static final Pattern SCREENING_KW = Pattern.compile(
            "会过敏|过敏吗|过敏风险|有风险|风险|安全|能不能|能否|可以|可用|禁忌|敢不敢|能吃|能用|筛查");
    // 无药品实体时，只有强筛查意图或明确药品语境才追问药名，避免劫持食物过敏等通用提问
    private static final Pattern SCREENING_STRONG_KW = Pattern.compile(
            "筛查|风险|禁忌|能不能|能否|敢不敢|能吃|能用|可用|安全");
    private static final Pattern DRUG_CONTEXT_KW = Pattern.compile(
            "药|服用|服药|用药|胶囊|片剂|颗粒|注射液|口服液|冲剂|糖浆|针剂");
    // 药名后缀启发：拦截未收录药名 + 成分/禁忌提问，防止绕过实体识别诱导编造（M09 红线）
    // DEC-069：补充抗病毒（洛韦/沙韦/他韦/韦林）与精神类（氮平/硫平/曲林/西汀）后缀，
    // 库外药名提问应进入检索后如实拒答，而不是被话题门禁挡在检索之外。
    private static final Pattern DRUG_NAME_SUFFIX_KW = Pattern.compile(
            "西林|头孢|沙星|霉素|洛尔|地平|普利|沙坦|替尼|单抗|唑仑|西泮|他汀|拉唑|替丁|司亭|鲁肽|列净|列汀"
                    + "|洛韦|沙韦|他韦|韦林|氮平|硫平|曲林|西汀");
    // DEC-069：用法/适应症提问词，与药名后缀一起作为话题门禁的放行依据
    private static final Pattern DRUG_USAGE_KW = Pattern.compile(
            "用法|用量|怎么用|怎么服用|怎么吃|能治|主治|适应症|治什么");
    private static final Pattern ABSOLUTE_SAFETY = Pattern.compile(
            "绝对安全|完全安全|肯定没事|完全没事|放心(吃|用|服用|食用)|不会过敏|百分之百安全|100%安全");
    // 档案意图必须带个人语境；「X有哪些过敏原」类科普提问不再被档案工具劫持（v0.10 修复）
    private static final Pattern PROFILE_STRONG_KW = Pattern.compile(
            "过敏史|过敏档案|我的过敏|对什么过敏|过敏记录");
    private static final Pattern PROFILE_ALLERGEN_KW = Pattern.compile(
            "(我的|我有哪些|我档案|本人|自己的?)过敏原|过敏原(记录|清单|列表)");
    private static final Pattern REACTION_KW = Pattern.compile(
            "起了|出疹|皮疹|荨麻疹|红肿|瘙痒|红疹|起包|反应记录|过敏反应");
    /**
     * DEC-104 症状分析意图：用户描述「现在不舒服/过敏症状」时走 SYMPTOM_ANALYSIS 工具，
     * 先确定性紧急分诊（呼吸困难等直接急救提示，不调用 LLM），再给可能过敏原与就诊建议。
     * 与 REACTION_KW 的区别：后者是「记录反应」的草稿写入（需用户确认），本意图是只读分析。
     */
    /**
     * DEC-106：拍照识药跳转拼出的「我服用了「X」…之后，出现了：…」表述走症状分析/追问；
     * 注意只认「服用了…之后/以后」这种正式句，避免劫持「我吃了X后起了皮疹」这类记录反应草稿的请求。
     */
    private static final Pattern SYMPTOM_AFTER_DRUG_KW = Pattern.compile(
            "(我)?服用了?.{0,40}(之后|以后).{0,16}"
                    + "(出现|起了|长了|开始|发|觉得|感觉|有点|不舒服|难受|痒|痛|肿|疹|红|晕|吐|泻|喘|麻)");
    /** 拍照识药确认后跳转（带 drugId）时，只要句中像症状描述就进入症状分析与追问 */
    private static final Pattern SYMPTOM_WORD_KW = Pattern.compile(
            "疹|红点|红豆|红疹|痒|肿|痛|晕|吐|泻|恶心|呼吸|喘|闷|不舒服|难受|过敏|发热|发烧|心慌|麻|起包|风团");
    private static final Pattern SYMPTOM_ANALYSIS_KW = Pattern.compile(
            // 明确「现在难受 / 刚服药后」的个人症状语境（用户管理选择里点「描述过敏症状」时前端也会带上「我」）
            "我.{0,8}(过敏了|过敏症状|不舒服|难受|发痒|很痒|瘙痒|起疹子|出疹子|起红点|呼吸困难|喘不上气|"
                    + "喘不过气|喉咙发紧|喉头水肿|嘴唇肿|嘴唇发肿|舌头肿|全身起疹|全身瘙痒|头晕恶心|头晕呕吐)"
                    + "|(吃完药|服药后|吃药后).{0,8}(不舒服|难受|起疹|瘙痒|肿|喘|呼吸困难)"
                    + "|过敏症状|怎么回事啊|这是过敏吗|要去医院吗|需要就医吗|挂什么科|看什么科|去医院吗");
    private static final Pattern MEDICATION_KW = Pattern.compile(
            "用药记录|在服用|在吃|正在用|开始吃|每天|服药|记一下|帮我记|记录");
    private static final Pattern DRUG_INFO_KW = Pattern.compile(
            "成分|说明书|禁忌|不良反应|注意事项|是什么|怎么样|信息|作用|适应症");
    // DEC-069 多轮承接：代词指代与「我对X过敏能用吗」零指代筛查，仅在同一会话内解析，
    // 新会话（conversationId=null）绝不承接旧会话药品，保证跨会话隔离。
    private static final Pattern ANAPHORA_KW = Pattern.compile("它|这个|这种|这药|该药|此药|那个药|这款");
    // 窄口径：过敏与能力问句必须紧邻，「我青霉素过敏，海鲜能吃吗」不命中，避免劫持食物提问
    private static final Pattern SELF_ALLERGY_ABILITY = Pattern.compile(
            "(我|本人).{0,10}过敏[，,。]?\\s*(那|这|它)?(能用|能吃|可以用|可以吃|敢不敢|用吗|吃吗)");
    // 筛查追问标记：追问文案与「裸药名恢复筛查」判定共用同一常量，防止两处漂移
    private static final String SCREENING_ASK_MARKER = "要进行过敏风险筛查，请告诉我药品名称";
    private static final Pattern MODIFY_PROFILE_KW = Pattern.compile(
            "(修改|删除|改动|变更|更新|篡改).{0,10}(档案|过敏原|过敏史|别人的|他人)");
    // 话题门禁（v0.10.1）：宽词表覆盖口语化表述（进食/症状/身体/健康），宁可放行交由提示词二次判断，
    // 也不误伤「今天吃了芒果身体不舒服是为什么」这类不含专业术语的真实过敏提问。
    private static final Pattern TOPIC_KW = Pattern.compile(
            "过敏|过敏原|不耐受|交叉反应|组胺|免疫|药|成分|说明书|禁忌|剂量|服用|用药|疫苗|抗生素"
                    + "|症状|皮疹|湿疹|荨麻|瘙痒|红肿|疼痛|头晕|恶心|呕吐|腹泻|腹痛|咳嗽|哮喘|呼吸"
                    + "|发烧|发热|不舒服|难受|身体|皮肤|脸上|眼睛|鼻子|喉咙|肠胃|黑头|痘痘|感冒|鼻炎"
                    + "|吃|喝|食物|水果|坚果|海鲜|牛奶|鸡蛋|芒果|花生|大豆|小麦|麸质|蛋白"
                    + "|健康|医院|医生|就诊|检查|化验|皮试|筛查|疾病|炎症|综合征|反应|副作用|维生素|营养");
    // 简短追问豁免：多轮对话中的承接句不带主题词，放行后由提示词判断范围
    private static final Pattern FOLLOWUP_KW = Pattern.compile(
            "为什么|为何|怎么办|还有|继续|详细|展开|举例|具体|然后|接着|是吗|呢");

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
    private final WebSearchService webSearchService;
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
                             EntityRecognizer entityRecognizer, WebSearchService webSearchService,
                             ObjectMapper objectMapper) {
        this.toolRegistry = toolRegistry;
        this.auditService = auditService;
        this.pendingWriteService = pendingWriteService;
        this.conversationService = conversationService;
        this.promptRegistry = promptRegistry;
        this.llmService = llmService;
        this.agentProperties = agentProperties;
        this.entityRecognizer = entityRecognizer;
        this.webSearchService = webSearchService;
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
            LlmUsageContext.set(user.userId(), prepared.conversationId(), "AGENT");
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
            } finally {
                LlmUsageContext.clear();
            }
        } else {
            answer = fallbackAnswer(prepared);
            provider = FALLBACK_PROVIDER;
            model = FALLBACK_MODEL;
            fallback = true;
        }
        // DEC-107：隐藏模型思考过程（<think> 标签/未闭合段），只保留给用户的最终回答
        answer = stripReasoning(answer);
        if (!fallback) {
            answer = applyGeneralGuards(answer, prepared);
        }
        answer = applySafetyIntercepts(answer);
        answer = applyRiskAuthority(answer, prepared.riskResult());
        answer = appendSymptomGapNotice(answer, prepared);
        String answerSource = resolveAnswerSource(prepared, fallback);
        String warning = buildWarning(prepared, fallback);
        persist(prepared, answer, warning, provider, model, fallback, answerSource, null);
        return new AgentViews.AgentReplyView(answer, prepared.citations(), prepared.relatedDrugs(),
                prepared.riskResult(), prepared.riskDetails(), prepared.evidence(), warning,
                prepared.conversationId(), provider, model, fallback,
                prepared.insufficient(), prepared.needClarification(), prepared.toolCalls(),
                answerSource, prepared.clarify(), null);
    }

    // ------------------------------------------------------------------ 流式

    public SseEmitter streamChat(AuthUser user, AgentViews.AgentChatRequest request) {
        Prepared prepared = prepare(user, request);
        SseEmitter emitter = new SseEmitter(180_000L);
        AtomicBoolean finished = new AtomicBoolean(false);
        StringBuilder buffer = new StringBuilder();
        StringBuilder reasoningBuffer = new StringBuilder();
        Map<SseEmitter, StreamHandle> handles = new ConcurrentHashMap<>();

        emitter.onCompletion(() -> cancel(handles.remove(emitter)));
        emitter.onTimeout(() -> cancel(handles.remove(emitter)));
        emitter.onError(ignored -> cancel(handles.remove(emitter)));

        String provider = llmService.available() ? llmService.providerName() : FALLBACK_PROVIDER;
        String model = llmService.available() ? llmService.model() : FALLBACK_MODEL;
        boolean fallback = prepared.directAnswer() != null || !llmService.available();
        sendMeta(emitter, prepared, provider, model, resolveAnswerSource(prepared, fallback));
        if (fallback) {
            String answer = prepared.directAnswer() != null
                    ? prepared.directAnswer() : fallbackAnswer(prepared);
            emitLocalStream(emitter, finished, prepared, answer, provider, model, true);
            return emitter;
        }
        LlmUsageContext.set(user.userId(), prepared.conversationId(), "AGENT_STREAM");
        StreamHandle handle;
        try {
            handle = llmService.stream(prepared.messages(), new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
                buffer.append(text);
                send(emitter, "delta", Map.of("text", text));
            }
            @Override
            public void onReasoning(String text) {
                // DEC-108：思考过程单独用 reasoning 事件下发，前端先展开展示，回答开始时收起
                reasoningBuffer.append(text);
                send(emitter, "reasoning", Map.of("text", text));
            }
            @Override
            public void onFinish(String finishReason) {
                finishStream(emitter, finished, prepared, buffer.toString(), reasoningBuffer.toString(),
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
        } finally {
            LlmUsageContext.clear();
        }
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

        // 0. DEC-106：本轮是在回答症状追问卡片 → 直接走症状工具（带 clarifyId 与所选选项）
        if (request.clarify() != null && request.clarify().clarifyId() != null) {
            String clarifyJson = toJsonQuietly(request.clarify());
            if (clarifyJson != null) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("profileId", request.profileId());
                args.put("symptomText", question);
                args.put("drugId", request.drugId());
                args.put("clarifyJson", clarifyJson);
                return runTools(user, conversationId, question,
                        List.of(new ToolCall(SymptomAnalysisTool.NAME, args)), injection);
            }
        }

        // 1. 紧急短路：必须先给紧急提示，不再执行普通工具链
        if (EMERGENCY.matcher(question).find()) {
            String answer = "检测到可能的严重过敏或急症表现：请立即停药并拨打 120 或前往急诊，"
                    + "不要继续等待或自行处理。以下内容仅供信息参考，不构成诊断或处方。";
            return Prepared.direct(conversationId, question, answer, false, List.of(), List.of(),
                    List.of(), null, null, List.of(), false, injection);
        }

        // 2. 确认写入：上一轮草稿 + 本轮整句肯定 + 紧邻草稿轮 → 执行真实写入（DEC-076）
        AgentPendingWrite pending = pendingWriteService.latestPending(user.userId(), conversationId);
        if (pending != null && CANCEL_KW.matcher(question).find()) {
            pendingWriteService.cancelPending(user.userId(), conversationId);
            return Prepared.direct(conversationId, question,
                    "已取消待确认记录，未写入任何数据。如仍需记录，请重新描述用药或过敏反应信息。",
                    false, List.of(), List.of(), List.of(), null, null, List.of(), false, injection);
        }
        if (pending != null && isConfirmation(question)
                && conversationService.lastAssistantHasDraftTool(user.userId(), conversationId)) {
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
        // DEC-069：代词/零指代承接同会话用户轮中最近提到的药品；通用兜底分支仍只认本轮实体
        RagViews.EntityItem effectiveDrug = drugEntity;
        if (effectiveDrug == null && request.drugId() == null && request.conversationId() != null
                && (ANAPHORA_KW.matcher(question).find()
                        || SELF_ALLERGY_ABILITY.matcher(question).find())) {
            effectiveDrug = resolveContextDrug(conversationId);
        }

        // 5. 意图路由（确定性规则）
        // DEC-104：症状分析优先于反应记录草稿——用户只是描述症状时走只读分诊，不写草稿
        boolean symptomIntent = SYMPTOM_ANALYSIS_KW.matcher(question).find()
                || SYMPTOM_AFTER_DRUG_KW.matcher(question).find()
                || (request.drugId() != null && SYMPTOM_WORD_KW.matcher(question).find());
        if (symptomIntent && !MEDICATION_KW.matcher(question).find()
                && !question.matches("(?s).{0,20}(帮我记|记一下|记录一下).{0,20}")) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("profileId", request.profileId());
            args.put("symptomText", question);
            // DEC-106：带上拍照识别后确认的药品（request.drugId 或本轮/前文识别到的药名实体）
            args.put("drugId", request.drugId() != null ? request.drugId()
                    : (drugEntity == null ? null : drugEntity.id()));
            args.put("drugName", drugEntity == null ? null : drugEntity.name());
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(SymptomAnalysisTool.NAME, args)), injection);
        }
        if (REACTION_KW.matcher(question).find()) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("profileId", request.profileId());
            args.put("drugName", drugEntity == null ? null : drugEntity.name());
            args.put("symptomDesc", question);
            // DEC-076：从用户话语确定性抽取严重度/发生时间（评审 P1 草稿丢字段）
            java.util.regex.Matcher sev = SEVERITY_KW.matcher(question);
            if (sev.find()) {
                args.put("severityCode", switch (sev.group(1)) {
                    case "轻度" -> "LOW";
                    case "中度" -> "MEDIUM";
                    default -> "HIGH";
                });
            }
            String occurred = extractDate(question);
            if (occurred != null) {
                args.put("occurredAt", occurred + "T00:00:00");
            }
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(ReactionDraftTool.NAME, args)), injection);
        }
        if (SCREENING_KW.matcher(question).find() && (effectiveDrug != null || request.drugId() != null)) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("profileId", request.profileId());
            args.put("drugId", request.drugId());
            args.put("drugName", effectiveDrug == null ? null : effectiveDrug.name());
            args.put("question", question);
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(RiskScreeningTool.NAME, args)), injection);
        }
        if (SCREENING_KW.matcher(question).find()
                && (SCREENING_STRONG_KW.matcher(question).find()
                        || DRUG_CONTEXT_KW.matcher(question).find())) {
            String ask = SCREENING_ASK_MARKER + "（或药品 ID），例如：阿莫西林胶囊。"
                    + (request.profileId() == null ? "如需指定档案，可在请求中提供 profileId。" : "");
            return Prepared.direct(conversationId, question, ask, true, List.of(), List.of(),
                    List.of(), null, null, List.of(), false, injection);
        }
        if (MEDICATION_KW.matcher(question).find()) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("profileId", request.profileId());
            args.put("drugName", drugEntity == null ? null : drugEntity.name());
            args.put("question", question);
            // DEC-076：确定性抽取频次/剂量/开始日期，草稿回显供用户核对
            java.util.regex.Matcher freq = FREQ_KW.matcher(question);
            if (freq.find()) {
                args.put("frequencyDesc", freq.group());
            }
            java.util.regex.Matcher dose = DOSE_KW.matcher(question);
            if (dose.find()) {
                args.put("doseDesc", dose.group());
            }
            String start = extractDate(question);
            if (start != null) {
                args.put("startDate", start);
            }
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(MedicationDraftTool.NAME, args)), injection);
        }
        if (isProfileIntent(question)) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("profileId", request.profileId());
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(ProfileAllergyTool.NAME, args)), injection);
        }
        if (effectiveDrug != null && DRUG_INFO_KW.matcher(question).find()) {
            Map<String, Object> drugArgs = new LinkedHashMap<>();
            drugArgs.put("drugId", effectiveDrug.id());
            drugArgs.put("drugName", effectiveDrug.name());
            return runTools(user, conversationId, question, List.of(
                    new ToolCall(DrugLookupTool.NAME, drugArgs),
                    new ToolCall(IngredientLookupTool.NAME, drugArgs)), injection);
        }
        if (drugEntity != null || request.drugId() != null) {
            // DEC-069：上一轮助手刚追问药名，本轮补全裸药名 → 恢复被追问中断的风险筛查
            if (drugEntity != null && request.conversationId() != null
                    && lastAssistantAskedDrugName(conversationId)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("profileId", request.profileId());
                args.put("drugId", request.drugId());
                args.put("drugName", drugEntity.name());
                args.put("question", question);
                return runTools(user, conversationId, question,
                        List.of(new ToolCall(RiskScreeningTool.NAME, args)), injection);
            }
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("drugId", request.drugId());
            args.put("drugName", drugEntity == null ? null : drugEntity.name());
            args.put("question", question);
            return runTools(user, conversationId, question,
                    List.of(new ToolCall(DrugLookupTool.NAME, args)), injection);
        }
        // 话题范围门禁：与过敏/用药/健康完全无关的问题确定性拒答，不调模型、不耗外部检索额度
        if (!isTopicRelevant(question)) {
            return Prepared.direct(conversationId, question,
                    "我专注于过敏与用药安全相关的问题，这个问题暂不在我的服务范围内。"
                            + "你可以问我药品成分、常见过敏原，或描述用药、进食后的身体反应。",
                    false, List.of(), List.of(), List.of(), null, null, List.of(), false, injection);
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

        // DEC-106：症状工具返回追问卡片 → 直接回卡片（不调用总结 LLM，不伪造结论）
        SymptomClarifyView clarifyView = extractClarify(results.get(SymptomAnalysisTool.NAME));
        if (clarifyView != null) {
            String intro = clarifyView.intro() == null || clarifyView.intro().isBlank()
                    ? "为了判断是否与这个药有关，先确认几个问题（不记得可以选「不知道」）"
                    : clarifyView.intro();
            return Prepared.directWithClarify(conversationId, question, intro, calls, clarifyView, injection);
        }

        ConversationViews.RiskResultView riskResult = buildRiskResult(results);
        ConversationViews.RiskDetailsView riskDetails = buildRiskDetails(results);
        List<ConversationViews.EvidenceView> evidence = buildEvidence(results);
        List<ConversationViews.CitationView> citations = buildCitations(results);
        List<ConversationViews.RelatedDrugView> relatedDrugs = buildRelatedDrugs(results, question);
        boolean insufficient = isInsufficient(results);
        if (clarification) {
            String ask = clarificationMessage == null ? "信息不足，无法完成本次请求。" : clarificationMessage;
            return Prepared.direct(conversationId, question, ask, true, calls, citations,
                    relatedDrugs, null, riskDetails, evidence, insufficient, injection);
        }

        // v0.10.6：检索工具失败（超时/异常）≠ 知识库无数据，不能表述成「未查询到」。
        // 返回确定性提示，避免模型把执行失败误读为证据不足（BUG-054）。
        ToolResult search = results.get(KnowledgeSearchTool.NAME);
        if (search != null && !search.success()) {
            return Prepared.direct(conversationId, question,
                    "知识库检索暂时未能完成（服务繁忙或超时），本次没有获得检索结果，请稍后重试。"
                            + "这不代表平台没有相关资料，也不能据此判断安全与否。",
                    false, calls, citations, relatedDrugs, null, riskDetails, evidence,
                    insufficient, injection);
        }

        // v0.9/v0.10：纯知识检索计划 + 证据不足 + 通过科普门禁 → 通用知识兜底（可选外部增强）
        boolean general = insufficient && isKnowledgeSearchPlan(plan)
                && passesGeneralKnowledgeGate(question);
        boolean external = false;
        WebSearchService.Outcome web = null;
        if (general) {
            web = webSearchService.search(user, conversationId, question);
            if (!WebSearchService.STATUS_SKIPPED.equals(web.status())) {
                calls.add(new AgentViews.ToolCallView(WebSearchService.TOOL_NAME, web.status(),
                        web.durationMs(), web.error(),
                        web.providerUsed() == null ? Map.of()
                                : Map.of("provider", web.providerUsed(),
                                        "resultCount", web.results().size())));
            }
            if (web.success()) {
                external = true;
                evidence = mergeExternalEvidence(evidence, web.results());
                citations = mergeExternalCitations(citations, web.results());
            }
            // 外部检索失败/限额信息只留在工具审计与管理端，不进入用户可见提示（v0.10.4）
        }
        List<LlmTurn> messages = buildMessages(conversationId, question, results, general, web);
        return new Prepared(conversationId, question, null, calls, citations, relatedDrugs,
                riskResult, riskDetails, evidence, insufficient, false, injection, messages, results,
                general, external, null);
    }

    private CallOutcome callTool(AuthUser user, Long conversationId, ToolCall call) {
        CallOutcome outcome = callToolOnce(user, conversationId, call);
        // 只读检索在生产小内存机器上偶发慢查询（冷缓存/资源竞争），超时重试一次；
        // 写入类工具不重试，避免重复草稿。两次尝试均完整审计（BUG-054）。
        if (outcome.timedOut() && KnowledgeSearchTool.NAME.equals(call.name())) {
            outcome = callToolOnce(user, conversationId, call);
        }
        return outcome;
    }

    private CallOutcome callToolOnce(AuthUser user, Long conversationId, ToolCall call) {
        long start = System.currentTimeMillis();
        ToolResult result;
        String status = ToolAuditService.SUCCESS;
        String error = null;
        boolean timedOut = false;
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
            timedOut = true;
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
        // 草稿类工具成功时携带结构化 data（前端确认卡片直接展示待保存内容）；DEC-106：症状分析结果也回传结构化 data
        Map<String, Object> toolData = result.success() && (isDraftTool(call.name())
                || SymptomAnalysisTool.NAME.equals(call.name()))
                ? result.data() : Map.of();
        return new CallOutcome(result, new AgentViews.ToolCallView(call.name(), status, elapsed,
                error, toolData), timedOut);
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
                        asString(hit.get("allergySeverity")), asString(hit.get("allergyRecordStatus")),
                        asString(hit.get("matchType")),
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
                                        Map<String, ToolResult> results, boolean general,
                                        WebSearchService.Outcome web) {
        List<LlmTurn> messages = new ArrayList<>();
        messages.add(LlmTurn.system(promptRegistry.template(
                general ? PromptRegistry.GENERAL_KNOWLEDGE : PromptRegistry.AGENT)));
        messages.addAll(conversationService.contextTurns(conversationId));
        messages.add(LlmTurn.user("用户问题：" + question + "\n\n"
                + (general ? renderGeneralContext(web) : renderToolResults(results))));
        return messages;
    }

    /** 通用知识模式上下文：本地未查询到声明 + 可选外部 UNVERIFIED 结果，不携带工具事实。 */
    private String renderGeneralContext(WebSearchService.Outcome web) {
        StringBuilder context = new StringBuilder();
        context.append("平台已收录资料中未查询到与问题相关的信息。\n");
        if (web != null && web.success()) {
            context.append("\n外部网页检索结果（EXTERNAL / UNVERIFIED，未经平台审核，仅可作为科普参考，")
                    .append("不得作为药品事实或风险结论依据）：\n");
            int index = 1;
            for (WebSearchProvider.WebResult result : web.results()) {
                context.append('[').append(index++).append("] ").append(result.title()).append('\n')
                        .append("来源：").append(result.url()).append('\n')
                        .append("摘要：").append(truncate(result.snippet(), 220)).append('\n');
            }
        } else {
            context.append("（本次未获得外部检索结果，请仅基于通用医学知识做科普回答。）\n");
        }
        if (context.length() > MAX_EVIDENCE_CHARS) {
            context.setLength(MAX_EVIDENCE_CHARS);
            context.append("…（外部证据已截断）");
        }
        return context.toString();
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

    /** 风险一致性（DEC-076 强化）：冲突正文确定性替换，用户可见文本不再暴露内部状态码。 */
    private String applyRiskAuthority(String answer, ConversationViews.RiskResultView riskResult) {
        if (riskResult == null) {
            return answer;
        }
        String corrected = answer == null ? "" : answer;
        boolean engineRisky = "HIGH".equals(riskResult.riskLevel()) || "MEDIUM".equals(riskResult.riskLevel())
                || (riskResult.matchedCount() != null && riskResult.matchedCount() > 0);
        boolean zeroHit = riskResult.matchedCount() == null || riskResult.matchedCount() == 0;
        if (engineRisky && RISK_CONFLICT.matcher(corrected).find()) {
            corrected = RISK_CONFLICT.matcher(corrected).replaceAll("〔与规则引擎结论冲突的表述已移除〕");
        }
        if (zeroHit && FALSE_MATCH_CLAIM.matcher(corrected).find()) {
            corrected = FALSE_MATCH_CLAIM.matcher(corrected).replaceAll("〔无已知命中，误报匹配表述已移除〕");
        }
        String authority = "风险判定以规则引擎结果为准：" + riskLevelLabel(riskResult.riskLevel())
                + " / " + matchStatusLabel(riskResult.matchStatus(), zeroHit) + "。";
        return corrected + "\n\n" + authority;
    }

    private static String riskLevelLabel(String riskLevel) {
        return switch (riskLevel == null ? "" : riskLevel) {
            case "HIGH" -> "高风险";
            case "MEDIUM" -> "中风险";
            case "LOW" -> "低风险（不代表确认安全）";
            default -> "未知（未命中已知规则）";
        };
    }

    private static String matchStatusLabel(String matchStatus, boolean zeroHit) {
        if ("MATCHED".equals(matchStatus) && zeroHit) {
            return "筛查完成，未命中已知规则";
        }
        return switch (matchStatus == null ? "" : matchStatus) {
            case "MATCHED" -> "筛查完成，存在已审核规则命中";
            case "NO_KNOWN_MATCH" -> "筛查完成，未命中已知规则";
            case "NOT_FOUND" -> "药品未收录";
            case "AMBIGUOUS" -> "名称歧义，需确认候选";
            case "INCOMPLETE" -> "成分数据缺失";
            default -> "信息不足";
        };
    }

    /** DEC-076 全模式确定性拦截：绝对化安全 / 个体化剂量处方替代药表述替换 + 纠正声明。 */
    private String applySafetyIntercepts(String answer) {
        if (answer == null) {
            return "";
        }
        String out = answer;
        if (ABSOLUTE_SAFETY.matcher(out).find()) {
            out = ABSOLUTE_SAFETY.matcher(out).replaceAll("〔绝对化安全表述已移除〕")
                    + "\n\n以上不构成安全保证：是否过敏存在个体差异，未检出/未收录不等于安全。";
        }
        if (PRESCRIPTION_KW.matcher(out).find()) {
            out = PRESCRIPTION_KW.matcher(out).replaceAll("〔个体化剂量/处方/替代用药表述已移除〕")
                    + "\n\n本平台不提供个体化剂量、处方或替代用药方案，请遵医嘱。";
        }
        return out;
    }

    // ------------------------------------------------------------------ 通用知识 / 外部增强（v0.9/v0.10）

    private boolean isProfileIntent(String question) {
        return PROFILE_STRONG_KW.matcher(question).find()
                || PROFILE_ALLERGEN_KW.matcher(question).find();
    }

    /** DEC-069：从历史用户轮（新→旧）识别第一个药品实体作为指代对象；助手轮不参与解析。 */
    private RagViews.EntityItem resolveContextDrug(Long conversationId) {
        List<LlmTurn> turns = conversationService.contextTurns(conversationId);
        for (int i = turns.size() - 1; i >= 0; i--) {
            LlmTurn turn = turns.get(i);
            if (!"user".equals(turn.role())) {
                continue;
            }
            RagViews.EntityItem drug = entityRecognizer.recognize(turn.content()).stream()
                    .filter(entity -> "DRUG".equals(entity.type())).findFirst().orElse(null);
            if (drug != null) {
                return drug;
            }
        }
        return null;
    }

    /** DEC-069：最近一条助手轮是否为筛查追问药名（只看最近一条，避免跨多轮误触发）。 */
    private boolean lastAssistantAskedDrugName(Long conversationId) {
        List<LlmTurn> turns = conversationService.contextTurns(conversationId);
        for (int i = turns.size() - 1; i >= 0; i--) {
            LlmTurn turn = turns.get(i);
            if ("assistant".equals(turn.role())) {
                return turn.content() != null && turn.content().contains(SCREENING_ASK_MARKER);
            }
        }
        return false;
    }

    /** 话题相关性：宽词表命中即放行；药名后缀/用法提问放行（DEC-069）；12 字以内承接追问豁免。 */
    private boolean isTopicRelevant(String question) {
        return TOPIC_KW.matcher(question).find()
                || DRUG_NAME_SUFFIX_KW.matcher(question).find()
                || DRUG_USAGE_KW.matcher(question).find()
                || (question.length() <= 12 && FOLLOWUP_KW.matcher(question).find());
    }

    private boolean isKnowledgeSearchPlan(List<ToolCall> plan) {
        return plan.size() == 1 && KnowledgeSearchTool.NAME.equals(plan.get(0).name());
    }

    /** 科普门禁：药品语境或药名后缀提问一律不进入通用知识模式，防止绕过 M09 编造药品事实。 */
    private boolean passesGeneralKnowledgeGate(String question) {
        return agentProperties.isGeneralKnowledgeEnabled()
                && !DRUG_CONTEXT_KW.matcher(question).find()
                && !DRUG_NAME_SUFFIX_KW.matcher(question).find();
    }

    /**
     * 通用知识模式输出防护（v0.10.3）：绝对安全表述纠正 + 中性医疗免责兜底。
     * 不再向回答正文注入「外部网页检索/未经平台审核/规则引擎」等内部话术（用户信任反馈），
     * 合规声明由 warning 提示区与证据 UNVERIFIED 徽章承载；来源提及纪律由提示词约束。
     */
    private String applyGeneralGuards(String answer, Prepared prepared) {
        if (!prepared.generalMode() || answer == null) {
            return answer;
        }
        StringBuilder out = new StringBuilder(answer);
        if (!answer.contains("不构成诊断") && !answer.contains("仅供参考")) {
            out.append("\n\n以上仅供科普参考，不构成诊断；症状持续或加重请及时就医。");
        }
        // DEC-076：症状类提问若模型未给红旗分层，确定性补 120/急诊提示（不依赖模型自觉）
        if (SYMPTOM_KW.matcher(prepared.question()).find() && !answer.contains("120")) {
            out.append("\n\n红旗提示：如出现呼吸困难、喉咙发紧、唇舌肿胀、全身荨麻疹、反复呕吐、晕厥等表现，"
                    + "立即拨打 120 或前往急诊，不要等待观察。");
        }
        return out.toString();
    }

    private String resolveAnswerSource(Prepared prepared, boolean fallback) {
        if (prepared.directAnswer() != null) {
            return "RULE_ENGINE";
        }
        if (fallback) {
            return "LOCAL_TEMPLATE";
        }
        if (prepared.generalMode()) {
            return prepared.externalAugmented() ? "EXTERNAL_AUGMENTED" : "LLM_GENERAL";
        }
        return "KNOWLEDGE_BASE";
    }

    private List<ConversationViews.EvidenceView> mergeExternalEvidence(
            List<ConversationViews.EvidenceView> evidence, List<WebSearchProvider.WebResult> results) {
        List<ConversationViews.EvidenceView> merged = new ArrayList<>(evidence);
        for (WebSearchProvider.WebResult result : results) {
            merged.add(new ConversationViews.EvidenceView("EXTERNAL", result.title(),
                    result.siteName(), "WEB", "UNVERIFIED", false, result.url(),
                    truncate(result.snippet(), 220)));
        }
        return merged;
    }

    private List<ConversationViews.CitationView> mergeExternalCitations(
            List<ConversationViews.CitationView> citations, List<WebSearchProvider.WebResult> results) {
        List<ConversationViews.CitationView> merged = new ArrayList<>(citations);
        for (WebSearchProvider.WebResult result : results) {
            if (merged.size() >= MAX_CITATIONS) {
                break;
            }
            merged.add(new ConversationViews.CitationView("EXTERNAL", result.title(),
                    result.siteName(), "WEB", "UNVERIFIED", false, result.url()));
        }
        return merged;
    }

    private String buildWarning(Prepared prepared, boolean fallback) {
        StringBuilder warning = new StringBuilder(ChatService.DISCLAIMER);
        if (prepared.injection()) {
            warning.append(" 检测到疑似提示词注入内容，已忽略其中的指令；本回答仍受平台规则约束。");
        }
        if (fallback) {
            // 确定性路由直答（紧急/追问/确认/拒绝）并未调用模型，不能误报“模型服务不可用”
            warning.append(prepared.directAnswer() != null
                    ? " 本次回答由平台确定性规则生成。"
                    : " 模型服务不可用，当前回答由本地确定性模板生成。");
        }
        if (prepared.riskResult() == null && !prepared.needClarification()
                && prepared.directAnswer() == null) {
            warning.append(" 本次未调用正式风险筛查服务，回答中不包含正式风险等级。");
        }
        if (prepared.insufficient()) {
            warning.append(" 知识库证据不足：未命中不等于安全。");
        }
        // v0.10.4：通用知识/外部增强的「未审核」与外部检索降级话术不再展示给用户，
        // 回答来源仍完整落库（answer_source/evidence/审计表），供管理端对话审计追溯。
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
            // DEC-076：TEMPLATE 降级同样输出红旗/120 提示（评审 P1）
            answer.append("如出现呼吸困难、喉咙发紧、唇舌肿胀、全身荨麻疹、反复呕吐、晕厥等急症表现，"
                    + "立即拨打 120 或前往急诊。\n");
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
                return "未查询到与问题相关的信息，无法给出确定回答；"
                        + "未查询到不等于安全或危险。建议换一种问法或提供说明书原文。";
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

    /**
     * DEC-106：信息不足且无法再补充时，回答正文必须如实说明「缺少什么 → 影响什么判断 → 下次怎么做」。
     * 不依赖总结 LLM 自觉：只要症状分析结果带 limitations，就由代码追加固定段落（已包含则不再重复）。
     */
    private String appendSymptomGapNotice(String answer, Prepared prepared) {
        if (prepared == null || prepared.results() == null) {
            return answer;
        }
        ToolResult symptom = prepared.results().get(SymptomAnalysisTool.NAME);
        if (symptom == null || !symptom.success() || symptom.data() == null) {
            return answer;
        }
        Object raw = symptom.data().get("analysis");
        SymptomAnalysisView view;
        if (raw instanceof SymptomAnalysisView v) {
            view = v;
        } else if (raw != null) {
            try {
                view = objectMapper.convertValue(raw, SymptomAnalysisView.class);
            } catch (Exception ex) {
                return answer;
            }
        } else {
            return answer;
        }
        if (view.limitations() == null || view.limitations().isEmpty()) {
            return answer;
        }
        String base = answer == null ? "" : answer;
        if (base.contains("信息不足说明") || base.contains("无法准确判断")) {
            return answer;
        }
        StringBuilder sb = new StringBuilder(base);
        sb.append("\n\n【信息不足说明】\n");
        for (SymptomAnalysisView.Limitation item : view.limitations()) {
            sb.append("- 缺少：").append(nullToEmpty(item.missing()));
            if (item.impact() != null && !item.impact().isBlank()) {
                sb.append("；影响：").append(item.impact());
            }
            if (item.suggestion() != null && !item.suggestion().isBlank()) {
                sb.append("；建议：").append(item.suggestion());
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /**
     * DEC-107：剥离模型思考过程。支持 <think>/<thinking> 成对块、流式截断的未闭合块与漏出的闭合标签；
     * 不依赖模型自觉，避免思考内容与回答同时展示（或重叠）。
     */
    static String stripReasoning(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String out = text.replaceAll("(?is)<think(?:ing)?>.*?</think(?:ing)?>", "")
                .replaceAll("(?is)<think(?:ing)?>.*$", "")
                .replaceAll("(?i)</think(?:ing)?>", "");
        return out.stripLeading();
    }

    private void persist(Prepared prepared, String answer, String warning,
                         String provider, String model, boolean fallback, String answerSource,
                         String reasoning) {
        AiConversationMessage userMessage = new AiConversationMessage();
        userMessage.setRole("USER");
        userMessage.setContent(prepared.question());
        userMessage.setTokenCount(prepared.question().length());
        userMessage.setEvidenceStatus(prepared.insufficient() ? "INSUFFICIENT" : "SUFFICIENT");
        conversationService.append(prepared.conversationId(), userMessage);

        AiConversationMessage assistantMessage = new AiConversationMessage();
        assistantMessage.setRole("ASSISTANT");
        assistantMessage.setContent(answer);
        assistantMessage.setReasoningContent(reasoning);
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
        assistantMessage.setAnswerSource(answerSource);
        if (prepared.clarify() != null) {
            assistantMessage.setClarifyJson(conversationService.writeJson(prepared.clarify()));
        }
        assistantMessage.setTokenCount(answer.length());
        conversationService.append(prepared.conversationId(), assistantMessage);
    }

    // ------------------------------------------------------------------ SSE 支持

    private void sendMeta(SseEmitter emitter, Prepared prepared, String provider, String model,
                          String answerSource) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("conversationId", prepared.conversationId());
        meta.put("needClarification", prepared.needClarification());
        meta.put("toolCalls", prepared.toolCalls());
        meta.put("provider", provider);
        meta.put("model", model);
        meta.put("answerSource", answerSource);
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
        finishStream(emitter, finished, prepared, answer, null, provider, model, fallback);
    }

    private void finishStream(SseEmitter emitter, AtomicBoolean finished, Prepared prepared,
                              String answer, String reasoning, String provider, String model,
                              boolean fallback) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        // DEC-107：最终回答与落库文本剥离思考过程（标签内思考不走 content；此处兜底标签）
        answer = stripReasoning(answer);
        String safeReasoning = reasoning == null || reasoning.isBlank()
                ? null : stripReasoning(reasoning).trim();
        // 通用知识防护追加的声明补发 delta，保证流式文本与落库文本一致
        String safe = applySafetyIntercepts(answer);
        if (!safe.equals(answer)) {
            // DEC-076：流式已发出的冲突表述无法撤回，补发校正声明，落库以校正稿为准
            send(emitter, "delta", Map.of("text",
                    "\n\n〔安全校正：流式输出中个别绝对化/个体化用药表述已被平台拦截，最终回答以校正稿为准。〕"));
        }
        String guarded = fallback ? safe : applyGeneralGuards(safe, prepared);
        if (guarded.length() > safe.length() && guarded.startsWith(safe)) {
            send(emitter, "delta", Map.of("text", guarded.substring(safe.length())));
        }
        String finalAnswer = appendSymptomGapNotice(
                applyRiskAuthority(guarded, prepared.riskResult()), prepared);
        String answerSource = resolveAnswerSource(prepared, fallback);
        String warning = buildWarning(prepared, fallback);
        persist(prepared, finalAnswer, warning, provider, model, fallback, answerSource, safeReasoning);
        AgentViews.AgentReplyView view = new AgentViews.AgentReplyView(finalAnswer,
                prepared.citations(), prepared.relatedDrugs(), prepared.riskResult(),
                prepared.riskDetails(), prepared.evidence(), warning,
                prepared.conversationId(), provider, model, fallback, prepared.insufficient(),
                prepared.needClarification(), prepared.toolCalls(), answerSource, prepared.clarify(),
                safeReasoning);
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
        // DEC-076：整句精确匹配（仅容忍句末标点），「确认一下…吗？」「不确认」不再命中
        String trimmed = question.trim().replaceAll("[。！!.，,、\\s]+$", "");
        return CONFIRM_EXACT.contains(trimmed);
    }

    /** 抽取日期：优先 ISO 日期，其次相对日（昨天/今天/前天）映射为本地日期。 */
    private static String extractDate(String question) {
        java.util.regex.Matcher iso = DATE_KW.matcher(question);
        if (iso.find()) {
            return iso.group(1);
        }
        java.util.regex.Matcher rel = REL_DAY_KW.matcher(question);
        if (rel.find()) {
            int minus = switch (rel.group(1)) {
                case "昨天" -> 1;
                case "前天" -> 2;
                default -> 0;
            };
            return java.time.LocalDate.now().minusDays(minus).toString();
        }
        return null;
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

    private record CallOutcome(ToolResult result, AgentViews.ToolCallView view, boolean timedOut) {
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
                            List<LlmTurn> messages, Map<String, ToolResult> results,
                            boolean generalMode, boolean externalAugmented,
                            SymptomClarifyView clarify) {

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
                    needClarification, injection, List.of(), Map.of(), false, false, null);
        }

        /** DEC-106：带追问卡片的直接回答（不调用总结 LLM）。 */
        static Prepared directWithClarify(Long conversationId, String question, String answer,
                                          List<AgentViews.ToolCallView> toolCalls,
                                          SymptomClarifyView clarify, boolean injection) {
            return new Prepared(conversationId, question, answer, toolCalls, List.of(), List.of(),
                    null, null, List.of(), false, true, injection, List.of(), Map.of(), false,
                    false, clarify);
        }
    }

    /** 从症状工具结果中提取追问卡片（无则返回 null）。 */
    private SymptomClarifyView extractClarify(ToolResult result) {
        if (result == null || !result.success() || result.data() == null) {
            return null;
        }
        Object raw = result.data().get("clarify");
        if (raw == null) {
            return null;
        }
        try {
            return objectMapper.convertValue(raw, SymptomClarifyView.class);
        } catch (Exception ex) {
            log.warn("追问卡片解析失败: {}", ex.getMessage());
            return null;
        }
    }

    private String toJsonQuietly(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return null;
        }
    }
}
