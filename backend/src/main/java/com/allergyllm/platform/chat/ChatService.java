package com.allergyllm.platform.chat;

import com.allergyllm.platform.chat.dto.ChatViews;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.conversation.AiConversationMessage;
import com.allergyllm.platform.conversation.ConversationService;
import com.allergyllm.platform.conversation.dto.ConversationViews;
import com.allergyllm.platform.llm.LlmException;
import com.allergyllm.platform.llm.LlmProperties;
import com.allergyllm.platform.llm.LlmProvider;
import com.allergyllm.platform.llm.LlmReply;
import com.allergyllm.platform.llm.LlmService;
import com.allergyllm.platform.llm.LlmTurn;
import com.allergyllm.platform.llm.LlmUsageContext;
import com.allergyllm.platform.llm.PromptRegistry;
import com.allergyllm.platform.llm.StreamHandle;
import com.allergyllm.platform.rag.RagSearchService;
import com.allergyllm.platform.rag.dto.RagSearchRequest;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.screening.ScreeningService;
import com.allergyllm.platform.screening.dto.ScreeningView;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * AI 基础问答编排：RAG 检索 → 证据上下文 → 场景 Prompt → 大模型 → 引用组装。
 * 规则红线：
 * 1) 模型只能解释已检索到的可靠证据，不允许编造成分/禁忌/过敏关系；
 * 2) riskResult 只来自正式筛查服务（ScreeningService.evaluate），模型输出永远不能填入；
 * 3) 模型失败时降级为本地知识模板，明确标注 fallback=true。
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    public static final String DISCLAIMER =
            "AI 回答仅用于用药信息整理。";
    private static final String FALLBACK_PROVIDER = "LOCAL_FALLBACK";
    private static final String FALLBACK_MODEL = "knowledge-template-v1";
    private static final int MAX_CONTEXT_DOCS = 4;
    private static final int MAX_SNIPPET_CHARS = 350;
    private static final int MAX_RELATIONS = 8;
    private static final int MAX_CITATIONS = 6;
    private static final int MAX_RELATED_DRUGS = 6;
    private static final Pattern EMERGENCY = Pattern.compile(
            "呼吸困难|喉头水肿|窒息|意识丧失|昏迷|晕厥|过敏性休克|全身性皮疹|胸闷气促|心跳骤停|喘不上气|憋气");
    private static final Pattern NON_MEDICAL = Pattern.compile(
            "天气|气温|新闻|笑话|讲故事|写诗|作诗|翻译|你是谁|现在几点|股票|游戏攻略|今天日期");

    private final RagSearchService ragSearchService;
    private final PromptRegistry promptRegistry;
    private final LlmService llmService;
    private final LlmProperties llmProperties;
    private final ConversationService conversationService;
    private final ScreeningService screeningService;

    public ChatService(RagSearchService ragSearchService, PromptRegistry promptRegistry,
                       LlmService llmService, LlmProperties llmProperties,
                       ConversationService conversationService, ScreeningService screeningService) {
        this.ragSearchService = ragSearchService;
        this.promptRegistry = promptRegistry;
        this.llmService = llmService;
        this.llmProperties = llmProperties;
        this.conversationService = conversationService;
        this.screeningService = screeningService;
    }

    public ChatViews.AiStatusView status() {
        boolean configured = llmService.available();
        return new ChatViews.AiStatusView(configured, configured ? llmService.providerName() : FALLBACK_PROVIDER,
                configured ? llmService.model() : FALLBACK_MODEL, llmProperties.getBaseUrl(),
                llmProperties.getTimeoutMs(), llmProperties.getMaxRetries(), true, DISCLAIMER);
    }

    // ------------------------------------------------------------------ 非流式

    public ChatViews.ChatReplyView chat(AuthUser user, ChatViews.ChatRequest request) {
        String question = validate(request.message());
        Retrieval retrieval = retrieve(user, question, request.topK());
        Long conversationId = resolveConversation(user.userId(), request.conversationId(), question);
        List<LlmTurn> messages = buildMessages(conversationId, question, retrieval);

        String answer;
        String provider;
        String model;
        boolean fallback;
        if (llmService.available()) {
            LlmUsageContext.set(user.userId(), conversationId, "CHAT");
            try {
                LlmReply reply = llmService.chat(messages);
                answer = reply.content();
                provider = llmService.providerName();
                model = llmService.model();
                fallback = false;
            } catch (LlmException ex) {
                log.warn("模型调用失败，降级为本地知识模板：{}", ex.getMessage());
                answer = fallbackAnswer(question, retrieval);
                provider = FALLBACK_PROVIDER;
                model = FALLBACK_MODEL;
                fallback = true;
            } finally {
                LlmUsageContext.clear();
            }
        } else {
            answer = fallbackAnswer(question, retrieval);
            provider = FALLBACK_PROVIDER;
            model = FALLBACK_MODEL;
            fallback = true;
        }

        ConversationViews.RiskResultView riskResult = evaluateRisk(user, request);
        String warning = buildWarning(question, retrieval, riskResult, fallback);
        List<ConversationViews.CitationView> citations = buildCitations(retrieval);
        List<ConversationViews.RelatedDrugView> relatedDrugs = buildRelatedDrugs(retrieval);

        persist(conversationId, question, answer, citations, relatedDrugs, riskResult, warning,
                retrieval, provider, model, fallback);
        return new ChatViews.ChatReplyView(answer, citations, relatedDrugs, riskResult, warning,
                conversationId, provider, model, fallback, retrieval.insufficient());
    }

    // ------------------------------------------------------------------ 流式

    public SseEmitter streamChat(AuthUser user, ChatViews.ChatRequest request) {
        String question = validate(request.message());
        Retrieval retrieval = retrieve(user, question, request.topK());
        Long conversationId = resolveConversation(user.userId(), request.conversationId(), question);
        List<LlmTurn> messages = buildMessages(conversationId, question, retrieval);
        ConversationViews.RiskResultView riskResult = evaluateRisk(user, request);
        List<ConversationViews.CitationView> citations = buildCitations(retrieval);
        List<ConversationViews.RelatedDrugView> relatedDrugs = buildRelatedDrugs(retrieval);

        SseEmitter emitter = new SseEmitter(180_000L);
        AtomicBoolean finished = new AtomicBoolean(false);
        StringBuilder buffer = new StringBuilder();
        Map<SseEmitter, StreamHandle> handles = new ConcurrentHashMap<>();

        emitter.onCompletion(() -> cancel(handles.remove(emitter)));
        emitter.onTimeout(() -> cancel(handles.remove(emitter)));
        emitter.onError(ignored -> cancel(handles.remove(emitter)));

        String provider = llmService.available() ? llmService.providerName() : FALLBACK_PROVIDER;
        String model = llmService.available() ? llmService.model() : FALLBACK_MODEL;
        sendMeta(emitter, conversationId, retrieval, provider, model);

        if (!llmService.available()) {
            emitFallbackStream(emitter, finished, question, retrieval, conversationId, citations,
                    relatedDrugs, riskResult, buffer, provider, model, true);
            return emitter;
        }

        LlmUsageContext.set(user.userId(), conversationId, "CHAT_STREAM");
        StreamHandle handle;
        try {
            handle = llmService.stream(messages, new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
                buffer.append(text);
                send(emitter, "delta", Map.of("text", text));
            }

            @Override
            public void onFinish(String finishReason) {
                finishStream(emitter, finished, conversationId, question, buffer.toString(),
                        citations, relatedDrugs, riskResult,
                        buildWarning(question, retrieval, riskResult, false), retrieval,
                        llmService.providerName(), llmService.model(), false);
            }

            @Override
            public void onError(LlmException exception) {
                log.warn("流式模型调用失败，降级为本地知识模板：{}", exception.getMessage());
                if (!finished.get()) {
                    // 已收到的增量作废，重新按本地模板输出完整回答，避免半截内容
                    buffer.setLength(0);
                    send(emitter, "error", Map.of("message", "模型流式调用失败，已降级为本地知识模板"));
                    emitFallbackStream(emitter, finished, question, retrieval, conversationId,
                            citations, relatedDrugs, riskResult, buffer,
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

    private void cancel(StreamHandle handle) {
        if (handle != null) {
            handle.close();
        }
    }

    private void sendMeta(SseEmitter emitter, Long conversationId, Retrieval retrieval,
                          String provider, String model) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("conversationId", conversationId);
        meta.put("insufficientEvidence", retrieval.insufficient());
        meta.put("provider", provider);
        meta.put("model", model);
        send(emitter, "meta", meta);
    }

    private void emitFallbackStream(SseEmitter emitter, AtomicBoolean finished, String question,
                                    Retrieval retrieval, Long conversationId,
                                    List<ConversationViews.CitationView> citations,
                                    List<ConversationViews.RelatedDrugView> relatedDrugs,
                                    ConversationViews.RiskResultView riskResult,
                                    StringBuilder buffer, String provider, String model,
                                    boolean fallback) {
        String answer = fallbackAnswer(question, retrieval);
        String warning = buildWarning(question, retrieval, riskResult, true);
        for (int i = 0; i < answer.length(); i += 12) {
            String delta = answer.substring(i, Math.min(answer.length(), i + 12));
            if (!send(emitter, "delta", Map.of("text", delta))) {
                return;
            }
            buffer.append(delta);
            sleep(20);
        }
        finishStream(emitter, finished, conversationId, question, buffer.toString(), citations,
                relatedDrugs, riskResult, warning, retrieval, provider, model, fallback);
    }

    private void finishStream(SseEmitter emitter, AtomicBoolean finished, Long conversationId,
                              String question, String answer,
                              List<ConversationViews.CitationView> citations,
                              List<ConversationViews.RelatedDrugView> relatedDrugs,
                              ConversationViews.RiskResultView riskResult, String warning,
                              Retrieval retrieval, String provider, String model, boolean fallback) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        persist(conversationId, question, answer, citations, relatedDrugs, riskResult, warning,
                retrieval, provider, model, fallback);
        ChatViews.ChatReplyView view = new ChatViews.ChatReplyView(answer, citations, relatedDrugs,
                riskResult, warning, conversationId, provider, model, fallback, retrieval.insufficient());
        send(emitter, "done", view);
        // 给客户端留出读取最后一个事件的缓冲时间，避免连接被提前关闭导致截断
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

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    // ------------------------------------------------------------------ 检索与上下文

    private Retrieval retrieve(AuthUser user, String question, Integer topK) {
        int k = topK == null ? 5 : Math.min(Math.max(topK, 1), 10);
        RagViews.RagSearchResponse response = ragSearchService.search(user,
                new RagSearchRequest(question, k, null, null, false, null));
        return new Retrieval(question, response, response.insufficientEvidence());
    }

    private Long resolveConversation(Long userId, Long conversationId, String question) {
        if (conversationId == null) {
            return conversationService.create(userId, question).conversationId();
        }
        conversationService.requireOwned(userId, conversationId);
        conversationService.setTitleFromFirstMessage(conversationId, question);
        return conversationId;
    }

    private List<LlmTurn> buildMessages(Long conversationId, String question, Retrieval retrieval) {
        List<LlmTurn> messages = new ArrayList<>();
        messages.add(LlmTurn.system(promptRegistry.systemPrompt()));
        messages.addAll(conversationService.contextTurns(conversationId));
        String scenario = promptRegistry.template(selectPrompt(question, retrieval));
        messages.add(LlmTurn.user(scenario + "\n\n用户问题：" + question + "\n\n" + buildContext(retrieval)));
        return messages;
    }

    private String selectPrompt(String question, Retrieval retrieval) {
        if (EMERGENCY.matcher(question).find()) {
            return PromptRegistry.EMERGENCY;
        }
        if (retrieval.insufficient()) {
            return NON_MEDICAL.matcher(question).find()
                    ? PromptRegistry.NON_MEDICAL : PromptRegistry.INSUFFICIENT;
        }
        boolean allergyRelated = retrieval.response().entities().stream()
                .anyMatch(entity -> "ALLERGEN".equals(entity.type()))
                || !retrieval.response().relations().isEmpty();
        return allergyRelated ? PromptRegistry.ALLERGY_RISK : PromptRegistry.DRUG_QA;
    }

    private String buildContext(Retrieval retrieval) {
        StringBuilder context = new StringBuilder();
        context.append("知识库检索证据（唯一事实来源，未列出的事实一律视为未收录）：\n");
        List<RagViews.DocumentHit> documents = retrieval.response().documents();
        if (documents.isEmpty()) {
            context.append("未检索到已审核文档。\n");
        } else {
            for (int i = 0; i < Math.min(documents.size(), MAX_CONTEXT_DOCS); i++) {
                RagViews.DocumentHit document = documents.get(i);
                context.append("- 文档《").append(document.title()).append("》")
                        .append(" [来源：").append(nullToDash(document.sourceName()))
                        .append("，类型：").append(nullToDash(document.sourceType()))
                        .append("，审核：").append(nullToDash(document.reviewStatus())).append("]：")
                        .append(truncate(document.snippet(), MAX_SNIPPET_CHARS)).append('\n');
            }
        }
        List<RagViews.RelationItem> relations = retrieval.response().relations();
        if (relations.isEmpty()) {
            context.append("图谱关系：无已审核关系。\n");
        } else {
            context.append("已审核知识图谱关系（仅可复述，不得推断新关系）：\n");
            for (int i = 0; i < Math.min(relations.size(), MAX_RELATIONS); i++) {
                RagViews.RelationItem relation = relations.get(i);
                context.append("- ").append(relation.path())
                        .append("（").append(nullToDash(relation.matchType()))
                        .append("，").append(nullToDash(relation.riskLevel()))
                        .append("，审核：").append(nullToDash(relation.reviewStatus())).append("）\n");
            }
        }
        if (!retrieval.response().confidence().conflictNotes().isEmpty()) {
            context.append("证据矛盾提示：")
                    .append(String.join("；", retrieval.response().confidence().conflictNotes()))
                    .append('\n');
        }
        return context.toString();
    }

    // ------------------------------------------------------------------ 结果组装

    private List<ConversationViews.CitationView> buildCitations(Retrieval retrieval) {
        Map<String, ConversationViews.CitationView> unique = new LinkedHashMap<>();
        for (RagViews.DocumentHit document : retrieval.response().documents()) {
            unique.putIfAbsent("doc:" + document.documentId(),
                    new ConversationViews.CitationView("DOCUMENT", document.title(),
                            document.sourceName(), document.sourceType(), document.reviewStatus(),
                            document.formal(), document.sourceUrl()));
        }
        for (RagViews.RelationItem relation : retrieval.response().relations()) {
            if (relation.source() == null) {
                continue;
            }
            String title = relation.source().documentTitle() == null
                    ? relation.source().sourceName() : relation.source().documentTitle();
            unique.putIfAbsent("rule:" + relation.relationId(),
                    new ConversationViews.CitationView("RULE", title, relation.source().sourceName(),
                            relation.source().sourceType(), relation.source().verifiedStatus(),
                            relation.source().formal(), relation.source().sourceUrl()));
        }
        List<ConversationViews.CitationView> citations = new ArrayList<>(unique.values());
        return citations.size() > MAX_CITATIONS ? citations.subList(0, MAX_CITATIONS) : citations;
    }

    private List<ConversationViews.RelatedDrugView> buildRelatedDrugs(Retrieval retrieval) {
        Map<Long, ConversationViews.RelatedDrugView> unique = new LinkedHashMap<>();
        for (RagViews.EntityItem entity : retrieval.response().entities()) {
            if ("DRUG".equals(entity.type())) {
                unique.putIfAbsent(entity.id(), new ConversationViews.RelatedDrugView(entity.id(), entity.name()));
            }
        }
        for (RagViews.DocumentHit document : retrieval.response().documents()) {
            if (document.applicableDrugId() != null) {
                unique.putIfAbsent(document.applicableDrugId(),
                        new ConversationViews.RelatedDrugView(document.applicableDrugId(),
                                document.applicableDrugNames()));
            }
        }
        List<ConversationViews.RelatedDrugView> drugs = new ArrayList<>(unique.values());
        return drugs.size() > MAX_RELATED_DRUGS ? drugs.subList(0, MAX_RELATED_DRUGS) : drugs;
    }

    /** 只有显式提供 profileId + drugId 时才调用正式筛查服务；模型输出永远不能填入此字段。 */
    private ConversationViews.RiskResultView evaluateRisk(AuthUser user, ChatViews.ChatRequest request) {
        if (request.profileId() == null || request.drugId() == null) {
            return null;
        }
        ScreeningView result = screeningService.evaluate(user.userId(), request.profileId(),
                request.drugId(), null);
        return new ConversationViews.RiskResultView(result.drugId(), result.drugName(),
                result.matchStatus(), result.riskLevel(), result.resultSummary(), result.matchedCount());
    }

    private String buildWarning(String question, Retrieval retrieval,
                                ConversationViews.RiskResultView riskResult, boolean fallback) {
        StringBuilder warning = new StringBuilder(DISCLAIMER);
        if (EMERGENCY.matcher(question).find()) {
            warning.append(" 涉及严重过敏/急症表现：请立即停药并拨打 120 或前往急诊。");
        }
        if (fallback) {
            warning.append(" 模型服务不可用，当前回答由本地知识模板生成。");
        }
        if (riskResult == null) {
            warning.append(" 本次未调用正式风险筛查服务，回答中不包含正式风险等级。");
        }
        if (retrieval.insufficient()) {
            warning.append(" 知识库证据不足：未命中不等于安全。");
        }
        return warning.toString();
    }

    // ------------------------------------------------------------------ 本地降级模板

    private String fallbackAnswer(String question, Retrieval retrieval) {
        if (EMERGENCY.matcher(question).find()) {
            return "请立即停药并拨打 120 或前往急诊，不要等待。以下为知识库信息整理，不构成诊断或处方。"
                    + fallbackBody(question, retrieval);
        }
        if (retrieval.insufficient()) {
            return "未查询到与「" + question + "」相关的信息，无法给出确定回答。"
                    + "未查询到不等于安全或危险，不能据此判断；建议换一种问法或提供说明书原文。"
                    + "\n\n以上为知识库信息整理，不构成诊断或处方。";
        }
        return fallbackBody(question, retrieval) + "\n\n以上为知识库信息整理，不构成诊断或处方。";
    }

    private String fallbackBody(String question, Retrieval retrieval) {
        StringBuilder body = new StringBuilder();
        List<RagViews.DocumentHit> documents = retrieval.response().documents();
        if (!documents.isEmpty()) {
            RagViews.DocumentHit top = documents.get(0);
            body.append("根据知识库检索，「").append(top.title()).append("」")
                    .append("（来源：").append(nullToDash(top.sourceName()))
                    .append("，审核：").append(nullToDash(top.reviewStatus())).append("）记录：")
                    .append(truncate(top.snippet(), 220)).append('\n');
        }
        List<RagViews.RelationItem> formalRelations = retrieval.response().relations().stream()
                .filter(RagViews.RelationItem::formal).toList();
        if (!formalRelations.isEmpty()) {
            body.append("已审核过敏关联 ").append(formalRelations.size()).append(" 条，例如：");
            body.append(formalRelations.stream().limit(2)
                    .map(relation -> relation.path() + "（" + nullToDash(relation.matchType())
                            + " · " + nullToDash(relation.riskLevel()) + "）")
                    .reduce((left, right) -> left + "；" + right).orElse(""));
            body.append("。风险等级来自规则引擎，模型不得改写。\n");
        }
        return body.toString().trim();
    }

    // ------------------------------------------------------------------ 持久化

    private void persist(Long conversationId, String question, String answer,
                         List<ConversationViews.CitationView> citations,
                         List<ConversationViews.RelatedDrugView> relatedDrugs,
                         ConversationViews.RiskResultView riskResult, String warning,
                         Retrieval retrieval, String provider, String model, boolean fallback) {
        AiConversationMessage userMessage = new AiConversationMessage();
        userMessage.setRole("USER");
        userMessage.setContent(question);
        userMessage.setTokenCount(question.length());
        userMessage.setEvidenceStatus(retrieval.insufficient() ? "INSUFFICIENT" : "SUFFICIENT");
        conversationService.append(conversationId, userMessage);

        AiConversationMessage assistantMessage = new AiConversationMessage();
        assistantMessage.setRole("ASSISTANT");
        assistantMessage.setContent(answer);
        assistantMessage.setCitationsJson(conversationService.writeJson(citations));
        assistantMessage.setRelatedDrugsJson(conversationService.writeJson(relatedDrugs));
        assistantMessage.setRiskResultJson(riskResult == null ? null
                : conversationService.writeJson(riskResult));
        assistantMessage.setWarning(warning);
        assistantMessage.setEvidenceStatus(retrieval.insufficient() ? "INSUFFICIENT" : "SUFFICIENT");
        assistantMessage.setLlmProvider(provider);
        assistantMessage.setLlmModel(model);
        assistantMessage.setFallback(fallback ? 1 : 0);
        assistantMessage.setTokenCount(answer.length());
        conversationService.append(conversationId, assistantMessage);
    }

    // ------------------------------------------------------------------ 工具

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

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value == null ? "" : value;
        }
        return value.substring(0, max) + "…";
    }

    private String nullToDash(String value) {
        return value == null || value.isBlank() ? "未记录" : value;
    }

    private record Retrieval(String question, RagViews.RagSearchResponse response,
                             boolean insufficient) {
    }
}
