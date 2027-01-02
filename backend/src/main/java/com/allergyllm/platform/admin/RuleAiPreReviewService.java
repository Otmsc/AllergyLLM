package com.allergyllm.platform.admin;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.admin.dto.RuleAiPreReviewView;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.knowledge.RuleAiPreReview;
import com.allergyllm.platform.kg.IngredientSource;
import com.allergyllm.platform.llm.LlmService;
import com.allergyllm.platform.llm.LlmTurn;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.IngredientSourceMapper;
import com.allergyllm.platform.mapper.KnowledgeAuditLogMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.RuleAiPreReviewMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 规则 AI 预审（DEC-105）：新规则/编辑/回滚/证据变更后自动入队，
 * 先确定性检查，再调用 LLM 输出结构化审核意见；AI 未完成前规则不可被人工审核通过，
 * AI 失败时可由管理员带原因强制人工审核（留痕）。
 */
@Service
public class RuleAiPreReviewService {

    private static final Logger log = LoggerFactory.getLogger(RuleAiPreReviewService.class);
    public static final String STATUS_QUEUED = "QUEUED";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_FAILED = "FAILED";
    private static final String PROMPT_VERSION = "AI_PRE_REVIEW_V1";
    private static final Set<String> MATCH_TYPES = Set.of("DIRECT", "CROSS_REACTIVITY", "RELATED", "UNCERTAIN");
    private static final Set<String> RISK_LEVELS = Set.of("HIGH", "MEDIUM", "LOW", "UNKNOWN");

    private static final String SYSTEM_PROMPT = String.join("\n",
            "你是安全用药平台的知识库规则审核助手。你的任务是预审一条「药物成分 → 过敏原」规则，为人工审核提供结构化参考。",
            "只评估给定信息的完整性、内部一致性与来源充分性；不要编造医学事实，不要给患者诊疗建议。",
            "必须只输出严格 JSON（不要 Markdown 代码块），字段为：",
            "decision（PASS=建议通过，FLAG=存在需人工核实的问题，REJECT=建议驳回）、",
            "confidence（0 到 1 的小数）、summary（不超过 120 字的中文摘要）、",
            "findings（数组，每项含 severity=HIGH|MEDIUM|LOW、field、message、suggestion）、",
            "suggestedMatchType（DIRECT|CROSS_REACTIVITY|RELATED|UNCERTAIN 或 null）、",
            "suggestedRiskLevel（HIGH|MEDIUM|LOW|UNKNOWN 或 null）。",
            "审核要点：1) 匹配方式（DIRECT 直接对应 / CROSS_REACTIVITY 交叉反应 / RELATED 相关 / UNCERTAIN 不确定）与风险等级（HIGH/MEDIUM/LOW/UNKNOWN）是否匹配；",
            "2) 匹配依据与来源（说明书/药典/数据库）是否能支撑结论；3) 证据原文摘录与定位是否充分；4) 是否存在同成分-过敏原重复或冲突规则。",
            "风险等级通常参考：直接对应多为 HIGH，交叉反应多为 MEDIUM 或 LOW，相关/不确定多为 LOW 或 UNKNOWN；若规则偏离常规需在 findings 中提示人工核实，但不要武断否定。",
            "免责声明：你的输出不构成医学结论，最终以人工审核为准。");

    private final RuleAiPreReviewMapper preReviewMapper;
    private final IngredientAllergenMapper ingredientAllergenMapper;
    private final IngredientMapper ingredientMapper;
    private final AllergenMapper allergenMapper;
    private final KnowledgeSourceMapper knowledgeSourceMapper;
    private final IngredientSourceMapper ingredientSourceMapper;
    private final KnowledgeAuditLogMapper auditLogMapper;
    private final LlmService llmService;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor;

    public RuleAiPreReviewService(RuleAiPreReviewMapper preReviewMapper,
                                  IngredientAllergenMapper ingredientAllergenMapper,
                                  IngredientMapper ingredientMapper,
                                  AllergenMapper allergenMapper,
                                  KnowledgeSourceMapper knowledgeSourceMapper,
                                  IngredientSourceMapper ingredientSourceMapper,
                                  KnowledgeAuditLogMapper auditLogMapper,
                                  LlmService llmService,
                                  ObjectMapper objectMapper) {
        this.preReviewMapper = preReviewMapper;
        this.ingredientAllergenMapper = ingredientAllergenMapper;
        this.ingredientMapper = ingredientMapper;
        this.allergenMapper = allergenMapper;
        this.knowledgeSourceMapper = knowledgeSourceMapper;
        this.ingredientSourceMapper = ingredientSourceMapper;
        this.auditLogMapper = auditLogMapper;
        this.llmService = llmService;
        this.objectMapper = objectMapper;
        AtomicInteger seq = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "rule-ai-pre-review-" + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    /** 规则创建/编辑/回滚后调用：重置为 QUEUED 并在事务提交后异步执行。 */
    public void enqueue(Long relationId, Long operatorUserId) {
        if (relationId == null) {
            return;
        }
        upsertQueued(relationId);
        Runnable task = () -> runPreReview(relationId, operatorUserId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executor.submit(task);
                }
            });
        } else {
            executor.submit(task);
        }
    }

    /** 批量回填存量规则：已有同内容 DONE 报告则跳过；返回入队数量。 */
    public int enqueueAll(Long operatorUserId) {
        List<IngredientAllergen> rules = ingredientAllergenMapper.selectList(
                Wrappers.<IngredientAllergen>lambdaQuery().orderByAsc(IngredientAllergen::getRelationId));
        int queued = 0;
        for (IngredientAllergen rule : rules) {
            RuleAiPreReview existing = findExisting(rule.getRelationId());
            String hash = ruleHash(rule);
            if (existing != null && STATUS_DONE.equals(existing.getAiStatus())
                    && hash.equals(existing.getRuleHash())) {
                continue;
            }
            upsertQueued(rule.getRelationId(), hash);
            executor.submit(() -> runPreReview(rule.getRelationId(), operatorUserId));
            queued++;
        }
        return queued;
    }

    public void retry(Long relationId, Long operatorUserId) {
        upsertQueued(relationId);
        executor.submit(() -> runPreReview(relationId, operatorUserId));
    }

    private void upsertQueued(Long relationId) {
        IngredientAllergen rule = ingredientAllergenMapper.selectById(relationId);
        if (rule == null) {
            return;
        }
        upsertQueued(relationId, ruleHash(rule));
    }

    private void upsertQueued(Long relationId, String hash) {
        RuleAiPreReview rec = findExisting(relationId);
        LocalDateTime now = LocalDateTime.now();
        if (rec == null) {
            rec = new RuleAiPreReview();
            rec.setRelationId(relationId);
            rec.setRuleHash(hash);
            rec.setAiStatus(STATUS_QUEUED);
            rec.setCreatedAt(now);
            rec.setUpdatedAt(now);
            preReviewMapper.insert(rec);
        } else {
            rec.setRuleHash(hash);
            rec.setAiStatus(STATUS_QUEUED);
            rec.setDecision(null);
            rec.setConfidence(null);
            rec.setFindingsJson(null);
            rec.setSuggestedMatchType(null);
            rec.setSuggestedRiskLevel(null);
            rec.setSummary(null);
            rec.setModel(null);
            rec.setPromptVersion(null);
            rec.setErrorMessage(null);
            rec.setForcedBy(null);
            rec.setForcedReason(null);
            rec.setReviewedAt(null);
            rec.setUpdatedAt(now);
            preReviewMapper.updateById(rec);
        }
    }

    public RuleAiPreReview findExisting(Long relationId) {
        if (relationId == null) {
            return null;
        }
        return preReviewMapper.selectOne(Wrappers.<RuleAiPreReview>lambdaQuery()
                .eq(RuleAiPreReview::getRelationId, relationId).last("LIMIT 1"));
    }

    /** 供页面查询单条规则当前预审报告。 */
    public RuleAiPreReviewView getView(Long relationId) {
        RuleAiPreReview rec = findExisting(relationId);
        if (rec == null) {
            return null;
        }
        return toView(rec);
    }

    public RuleAiPreReviewView toView(RuleAiPreReview rec) {
        List<RuleAiPreReviewView.Finding> findings = new ArrayList<>();
        if (rec.getFindingsJson() != null && !rec.getFindingsJson().isBlank()) {
            try {
                JsonNode arr = objectMapper.readTree(rec.getFindingsJson());
                if (arr.isArray()) {
                    for (JsonNode n : arr) {
                        findings.add(new RuleAiPreReviewView.Finding(text(n, "severity"),
                                text(n, "code"), text(n, "field"), text(n, "message"),
                                text(n, "suggestion")));
                    }
                }
            } catch (Exception ignored) {
                // 报告损坏时仍返回状态
            }
        }
        return new RuleAiPreReviewView(rec.getRelationId(), rec.getRuleHash(), rec.getAiStatus(),
                rec.getDecision(), rec.getConfidence(), rec.getSummary(), findings,
                rec.getSuggestedMatchType(), rec.getSuggestedRiskLevel(), rec.getModel(),
                rec.getPromptVersion(), rec.getErrorMessage(), rec.getForcedBy(), rec.getForcedReason(),
                rec.getReviewedAt(), rec.getUpdatedAt());
    }

    /** 人工审核门禁：AI 未完成时阻断；AI 失败可带原因强制人工。 */
    public RuleAiPreReview assertCanHumanReview(Long operatorUserId, Long relationId, boolean forceReview, String reason) {
        RuleAiPreReview rec = findExisting(relationId);
        if (rec == null) {
            upsertQueued(relationId);
            throw new IllegalStateException("AI_PRE_REVIEW_REQUIRED");
        }
        String status = rec.getAiStatus();
        if (STATUS_DONE.equals(status)) {
            return rec;
        }
        if (STATUS_FAILED.equals(status) || STATUS_QUEUED.equals(status) || STATUS_RUNNING.equals(status)) {
            boolean failed = STATUS_FAILED.equals(status);
            if (failed && forceReview) {
                if (reason == null || reason.isBlank()) {
                    throw new IllegalStateException("AI_PRE_REVIEW_FORCE_REASON_REQUIRED");
                }
                rec.setForcedBy(operatorUserId);
                rec.setForcedReason(reason.trim());
                rec.setUpdatedAt(LocalDateTime.now());
                preReviewMapper.updateById(rec);
                return rec;
            }
            throw new IllegalStateException(failed ? "AI_PRE_REVIEW_FAILED" : "AI_PRE_REVIEW_PENDING");
        }
        throw new IllegalStateException("AI_PRE_REVIEW_PENDING");
    }

    /** 同步执行一次预审（异步线程与测试直接调用）。 */
    public RuleAiPreReview runPreReview(Long relationId, Long operatorUserId) {
        RuleAiPreReview rec = findExisting(relationId);
        IngredientAllergen rule = ingredientAllergenMapper.selectById(relationId);
        if (rec == null || rule == null) {
            return rec;
        }
        rec.setAiStatus(STATUS_RUNNING);
        rec.setUpdatedAt(LocalDateTime.now());
        preReviewMapper.updateById(rec);
        try {
            Ingredient ingredient = ingredientMapper.selectById(rule.getIngredientId());
            Allergen allergen = allergenMapper.selectById(rule.getAllergenId());
            KnowledgeSource source = rule.getSourceId() == null ? null : knowledgeSourceMapper.selectById(rule.getSourceId());
            boolean sourceLinkVerified = rule.getSourceId() != null
                    && ingredientSourceMapper.selectCount(Wrappers.<IngredientSource>lambdaQuery()
                    .eq(IngredientSource::getIngredientId, rule.getIngredientId())
                    .eq(IngredientSource::getSourceId, rule.getSourceId())
                    .eq(IngredientSource::getVerifiedStatus, "VERIFIED")) > 0;

            List<Map<String, Object>> findings = new ArrayList<>();
            if (source == null) {
                findings.add(finding("HIGH", "SOURCE_MISSING", "sourceId", "规则未关联知识来源", "补充来源并完成核验"));
            } else if (!sourceLinkVerified) {
                findings.add(finding("HIGH", "SOURCE_UNVERIFIED", "sourceId", "来源未在该成分核验为 VERIFIED", "先在成分-来源关联中核验来源"));
            }
            if (isBlank(rule.getEvidenceQuote())) {
                findings.add(finding("MEDIUM", "EVIDENCE_QUOTE_MISSING", "evidenceQuote", "未填写来源原文摘录", "补充说明书/药典原文片段"));
            }
            if (isBlank(rule.getEvidenceLocator())) {
                findings.add(finding("LOW", "EVIDENCE_LOCATOR_MISSING", "evidenceLocator", "未填写原文定位", "补充章节、页码或 URL"));
            }
            if (isBlank(rule.getEvidenceLevel())) {
                findings.add(finding("LOW", "EVIDENCE_LEVEL_MISSING", "evidenceLevel", "未填写证据等级", "按 A/B/C/D 标注证据强度"));
            }
            if (rule.getMatchBasis() == null || rule.getMatchBasis().trim().length() < 8) {
                findings.add(finding("MEDIUM", "BASIS_TOO_SHORT", "matchBasis", "匹配依据过短，难以支撑审核", "补充具体药理/说明书依据"));
            }
            if ("DIRECT".equals(rule.getMatchType()) && "LOW".equals(rule.getRiskLevel())) {
                findings.add(finding("MEDIUM", "MATCH_RISK_MISMATCH", "riskLevel", "直接对应却标为低风险，请核实", "确认风险等级与匹配方式是否一致"));
            }
            if ("CROSS_REACTIVITY".equals(rule.getMatchType()) && "HIGH".equals(rule.getRiskLevel())) {
                findings.add(finding("MEDIUM", "MATCH_RISK_MISMATCH", "riskLevel", "交叉反应标为高风险，请核实依据是否充分", "确认是否有说明书明确依据"));
            }
            long samePair = ingredientAllergenMapper.selectCount(Wrappers.<IngredientAllergen>lambdaQuery()
                    .eq(IngredientAllergen::getIngredientId, rule.getIngredientId())
                    .eq(IngredientAllergen::getAllergenId, rule.getAllergenId())
                    .ne(IngredientAllergen::getRelationId, relationId));
            if (samePair > 0) {
                findings.add(finding("MEDIUM", "SAME_PAIR_CONFLICT", "ingredientId/allergenId",
                        "同一成分-过敏原存在多条规则，可能重复或冲突", "人工确认是否保留并区分匹配方式/风险等级"));
            }

            String llmDecision = null;
            String llmSummary = null;
            BigDecimal confidence = null;
            String suggestedMatch = null;
            String suggestedRisk = null;
            String errorMessage = null;
            String model = null;
            if (!llmService.available()) {
                errorMessage = "未配置 LLM，仅完成确定性检查";
            } else {
                try {
                    model = llmService.model();
                    String userPrompt = objectMapper.writeValueAsString(Map.ofEntries(
                            Map.entry("ingredient", ingredient == null ? "未记录" : ingredient.getStandardName()),
                            Map.entry("allergen", allergen == null ? "未记录" : allergen.getStandardName()),
                            Map.entry("matchType", rule.getMatchType()),
                            Map.entry("riskLevel", rule.getRiskLevel()),
                            Map.entry("matchBasis", rule.getMatchBasis() == null ? "" : rule.getMatchBasis()),
                            Map.entry("evidenceLevel", nullToEmpty(rule.getEvidenceLevel())),
                            Map.entry("evidenceQuote", nullToEmpty(rule.getEvidenceQuote())),
                            Map.entry("evidenceLocator", nullToEmpty(rule.getEvidenceLocator())),
                            Map.entry("sourceName", source == null ? "" : source.getSourceName()),
                            Map.entry("sourceType", source == null ? "" : nullToEmpty(source.getSourceType())),
                            Map.entry("publisher", source == null ? "" : nullToEmpty(source.getPublisher())),
                            Map.entry("documentTitle", source == null ? "" : nullToEmpty(source.getDocumentTitle())),
                            Map.entry("documentNo", source == null ? "" : nullToEmpty(source.getDocumentNo())),
                            Map.entry("sourceUrl", source == null ? "" : nullToEmpty(source.getSourceUrl())),
                            Map.entry("sourceVerified", sourceLinkVerified),
                            Map.entry("samePairRuleCount", samePair),
                            Map.entry("deterministicFindings", findings)));
                    var reply = llmService.chat(List.of(LlmTurn.system(SYSTEM_PROMPT), LlmTurn.user(userPrompt)));
                    JsonNode json = parseJson(reply.content());
                    llmDecision = normalizeEnum(text(json, "decision"), Set.of("PASS", "FLAG", "REJECT"));
                    llmSummary = text(json, "summary");
                    if (json.has("confidence") && json.get("confidence").isNumber()) {
                        double c = json.get("confidence").asDouble();
                        confidence = BigDecimal.valueOf(Math.max(0, Math.min(1, c))).setScale(2, java.math.RoundingMode.HALF_UP);
                    }
                    String sm = normalizeEnum(text(json, "suggestedMatchType"), MATCH_TYPES);
                    String sr = normalizeEnum(text(json, "suggestedRiskLevel"), RISK_LEVELS);
                    suggestedMatch = sm;
                    suggestedRisk = sr;
                    JsonNode llmFindings = json.get("findings");
                    if (llmFindings != null && llmFindings.isArray()) {
                        for (JsonNode n : llmFindings) {
                            String severity = text(n, "severity");
                            severity = severity == null ? "LOW" : severity.toUpperCase(Locale.ROOT);
                            if (!Set.of("HIGH", "MEDIUM", "LOW").contains(severity)) {
                                severity = "LOW";
                            }
                            findings.add(finding(severity, "AI_FINDING", nullToEmpty(text(n, "field")),
                                    defaultText(text(n, "message"), "AI 未给出说明"),
                                    defaultText(text(n, "suggestion"), "")));
                        }
                    }
                } catch (Exception ex) {
                    errorMessage = "AI 预审调用失败：" + shorten(ex.getMessage(), 400);
                    log.warn("规则 #{} AI 预审失败: {}", relationId, ex.getMessage());
                }
            }

            boolean hasHigh = findings.stream().anyMatch(f -> "HIGH".equals(f.get("severity")));
            String decision = llmDecision;
            if (decision == null) {
                decision = hasHigh ? "FLAG" : "PASS";
            } else if ("PASS".equals(decision) && hasHigh) {
                decision = "FLAG";
            }
            if (llmDecision == null && errorMessage != null) {
                // LLM 不可用或失败时，若确定性检查无 HIGH 也标 FLAG 以提示人工注意（报告仍 FAILED 可用强制人工）
                decision = hasHigh ? "FLAG" : "FLAG";
            }
            if (confidence == null) {
                confidence = hasHigh ? BigDecimal.valueOf(0.4) : BigDecimal.valueOf(0.6);
            }
            String summary = llmSummary;
            if (isBlank(summary)) {
                summary = hasHigh ? "存在高优先级问题，请人工重点核实"
                        : (findings.isEmpty() ? "确定性检查未发现问题" : "存在若干待完善项，请人工复核");
            }
            rec.setRuleHash(ruleHash(rule));
            rec.setFindingsJson(objectMapper.writeValueAsString(findings));
            rec.setSuggestedMatchType(suggestedMatch);
            rec.setSuggestedRiskLevel(suggestedRisk);
            rec.setConfidence(confidence);
            rec.setSummary(shorten(summary, 500));
            rec.setModel(model == null ? null : shorten(model, 100));
            rec.setPromptVersion(PROMPT_VERSION);
            if (errorMessage != null && llmDecision == null) {
                rec.setAiStatus(STATUS_FAILED);
                rec.setErrorMessage(shorten(errorMessage, 500));
                rec.setDecision(null);
            } else {
                rec.setAiStatus(STATUS_DONE);
                rec.setDecision(decision);
                rec.setErrorMessage(null);
            }
            rec.setReviewedAt(LocalDateTime.now());
            rec.setUpdatedAt(LocalDateTime.now());
            preReviewMapper.updateById(rec);
            audit(operatorUserId, relationId, rec);
            return rec;
        } catch (Exception ex) {
            rec.setAiStatus(STATUS_FAILED);
            rec.setErrorMessage(shorten("预审异常：" + ex.getMessage(), 500));
            rec.setUpdatedAt(LocalDateTime.now());
            preReviewMapper.updateById(rec);
            log.warn("规则 #{} 预审异常", relationId, ex);
            return rec;
        }
    }

    private void audit(Long operatorUserId, Long relationId, RuleAiPreReview rec) {
        try {
            KnowledgeAuditLog log = new KnowledgeAuditLog();
            log.setOperatorUserId(operatorUserId);
            log.setEntityType("RULE");
            log.setEntityId(relationId);
            log.setOperationType("AI_PRE_REVIEW");
            log.setAfterData(objectMapper.writeValueAsString(Map.of(
                    "aiStatus", rec.getAiStatus(),
                    "decision", rec.getDecision() == null ? "" : rec.getDecision(),
                    "summary", rec.getSummary() == null ? "" : rec.getSummary(),
                    "promptVersion", PROMPT_VERSION)));
            log.setChangeReason("AI 预审：" + (rec.getDecision() == null ? rec.getAiStatus() : rec.getDecision()));
            log.setCreatedAt(LocalDateTime.now());
            auditLogMapper.insert(log);
        } catch (Exception ignored) {
            // 审计失败不影响预审结果
        }
    }

    private static Map<String, Object> finding(String severity, String code, String field,
                                               String message, String suggestion) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("severity", severity);
        m.put("code", code);
        m.put("field", field);
        m.put("message", message);
        m.put("suggestion", suggestion);
        return m;
    }

    private static String ruleHash(IngredientAllergen rule) {
        String raw = String.join("|",
                String.valueOf(rule.getRelationId()), String.valueOf(rule.getIngredientId()),
                String.valueOf(rule.getAllergenId()), nullToEmpty(rule.getMatchType()),
                nullToEmpty(rule.getRiskLevel()), nullToEmpty(rule.getMatchBasis()),
                String.valueOf(rule.getSourceId()), nullToEmpty(rule.getEvidenceLevel()),
                nullToEmpty(rule.getEvidenceQuote()), nullToEmpty(rule.getEvidenceLocator()));
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return Integer.toHexString(raw.hashCode());
        }
    }

    private JsonNode parseJson(String content) throws Exception {
        String text = content == null ? "" : content.trim();
        if (text.startsWith("```")) {
            int first = text.indexOf('\n');
            int last = text.lastIndexOf("```");
            if (first >= 0 && last > first) {
                text = text.substring(first + 1, last).trim();
            }
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            text = text.substring(start, end + 1);
        }
        return objectMapper.readTree(text);
    }

    private static String normalizeEnum(String value, Set<String> allowed) {
        if (value == null) {
            return null;
        }
        String v = value.trim().toUpperCase(Locale.ROOT);
        return allowed.contains(v) ? v : null;
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return null;
        }
        String v = node.get(field).asText();
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String defaultText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String shorten(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
