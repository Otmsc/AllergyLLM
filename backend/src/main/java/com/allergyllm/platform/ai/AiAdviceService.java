package com.allergyllm.platform.ai;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.ai.dto.AiAdviceView;
import com.allergyllm.platform.mapper.AiAdviceRecordMapper;
import com.allergyllm.platform.screening.ScreeningService;
import com.allergyllm.platform.screening.dto.ScreeningView;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 辅助建议服务：负责权限校验、最小输入构建、提供方选择、失败降级与调用记录落库。
 * 规则引擎结论只读，本服务不参与、也不修改风险判定。
 */
@Service
public class AiAdviceService {

    public static final String PROMPT_VERSION = "v1";
    public static final String DISCLAIMER =
            "AI 辅助建议仅用于信息整理，不构成诊断或处方；风险判定以规则引擎结果为准，用药请遵医嘱。";
    private static final int MAX_INPUT_SUMMARY = 1000;
    private static final int MAX_ERROR_LENGTH = 480;

    private final ScreeningService screeningService;
    private final AiAdviceRecordMapper adviceMapper;
    private final TemplateAdviceProvider templateProvider;
    private final OpenAiCompatibleProvider openAiProvider;
    private final ObjectMapper objectMapper;

    public AiAdviceService(ScreeningService screeningService, AiAdviceRecordMapper adviceMapper,
                           TemplateAdviceProvider templateProvider, OpenAiCompatibleProvider openAiProvider,
                           ObjectMapper objectMapper) {
        this.screeningService = screeningService;
        this.adviceMapper = adviceMapper;
        this.templateProvider = templateProvider;
        this.openAiProvider = openAiProvider;
        this.objectMapper = objectMapper;
    }

    /**
     * 读取该筛查最近一次 AI 建议；无记录返回 null。
     * 先通过 ScreeningService.get 完成档案访问权限校验。
     */
    public AiAdviceView latest(Long userId, Long screeningId) {
        ScreeningView screening = screeningService.get(userId, screeningId);
        AiAdviceRecord record = adviceMapper.selectOne(Wrappers.<AiAdviceRecord>lambdaQuery()
                .eq(AiAdviceRecord::getScreeningId, screeningId)
                .orderByDesc(AiAdviceRecord::getAdviceId)
                .last("LIMIT 1"));
        if (record == null) {
            return null;
        }
        AdviceSections fallback = templateProvider.sectionsOf(toInput(screening));
        AdviceSections sections = parseSections(record.getResponseText(), fallback);
        return toView(record, sections, "FAILED".equals(record.getRequestStatus()));
    }

    /**
     * 生成（或重新生成）AI 辅助建议并写入调用记录。
     */
    public AiAdviceView generate(Long userId, Long screeningId) {
        ScreeningView screening = screeningService.get(userId, screeningId);
        AiAdviceInput input = toInput(screening);
        boolean external = openAiProvider.available();
        AiAdviceProvider provider = external ? openAiProvider : templateProvider;

        long start = System.currentTimeMillis();
        AiAdviceProvider.AdviceResult result;
        boolean fallback = false;
        String error = null;
        try {
            result = provider.generate(input);
        } catch (Exception ex) {
            fallback = true;
            error = truncate(ex.getMessage() == null ? "模型调用失败" : ex.getMessage(), MAX_ERROR_LENGTH);
            result = templateProvider.generate(input);
        }
        int latency = (int) Math.min(Integer.MAX_VALUE, System.currentTimeMillis() - start);

        AiAdviceRecord record = new AiAdviceRecord();
        record.setScreeningId(screeningId);
        // 失败降级时，落库内容实际来自规则模板，provider/model 如实记录为模板，
        // 外部调用失败原因写入 error_message，避免把模板内容冒充模型输出。
        record.setProvider(fallback ? templateProvider.name() : provider.name());
        record.setModelName(fallback ? templateProvider.model() : provider.model());
        record.setPromptVersion(PROMPT_VERSION);
        record.setInputSummary(buildInputSummary(input));
        record.setResponseText(result.rawText());
        record.setRequestStatus(fallback ? "FAILED" : "SUCCESS");
        record.setErrorMessage(error);
        record.setPromptTokens(result.promptTokens());
        record.setCompletionTokens(result.completionTokens());
        record.setLatencyMs(latency);
        record.setCreatedAt(LocalDateTime.now());
        adviceMapper.insert(record);
        return toView(record, result.sections(), fallback);
    }

    AiAdviceInput toInput(ScreeningView screening) {
        List<AiAdviceInput.Hit> hits = screening.details() == null ? List.of()
                : screening.details().stream()
                .filter(detail -> "HIT".equals(detail.matchStatus()))
                .map(detail -> new AiAdviceInput.Hit(
                        detail.ingredientName(), detail.allergenName(), detail.matchType(), screening.riskLevel()))
                .toList();
        String drugName = screening.drugName() != null ? screening.drugName() : screening.inputDrugName();
        return new AiAdviceInput(drugName, screening.matchStatus(), screening.riskLevel(),
                screening.matchedCount() == null ? 0 : screening.matchedCount(),
                screening.resultSummary(), hits);
    }

    String buildInputSummary(AiAdviceInput input) {
        StringBuilder sb = new StringBuilder();
        sb.append("药品=").append(input.drugName() == null ? "未记录" : input.drugName());
        sb.append("；状态=").append(input.matchStatus() == null ? "未记录" : input.matchStatus());
        sb.append("；风险=").append(input.riskLevel() == null ? "未记录" : input.riskLevel());
        sb.append("；命中=").append(input.matchedCount());
        if (input.hits() != null && !input.hits().isEmpty()) {
            sb.append("；明细=");
            sb.append(input.hits().stream().limit(5)
                    .map(hit -> hit.ingredientName() + "→" + hit.allergenName()
                            + "(" + hit.matchType() + "/" + hit.riskLevel() + ")")
                    .reduce((a, b) -> a + "，" + b).orElse(""));
        }
        return truncate(sb.toString(), MAX_INPUT_SUMMARY);
    }

    private AdviceSections parseSections(String responseText, AdviceSections fallback) {
        if (responseText == null || responseText.isBlank()) {
            return fallback;
        }
        try {
            JsonNode node = objectMapper.readTree(responseText);
            return new AdviceSections(
                    textOr(node, "explanation", fallback.explanation()),
                    textOr(node, "alternatives", fallback.alternatives()),
                    textOr(node, "seeDoctor", fallback.seeDoctor()),
                    textOr(node, "emergency", fallback.emergency()));
        } catch (Exception ex) {
            return fallback;
        }
    }

    private String textOr(JsonNode node, String field, String defaultValue) {
        String value = node.path(field).asText("");
        return value.isBlank() ? defaultValue : value;
    }

    private AiAdviceView toView(AiAdviceRecord record, AdviceSections sections, boolean fallback) {
        return new AiAdviceView(record.getAdviceId(), record.getScreeningId(), record.getProvider(),
                record.getModelName(), record.getPromptVersion(), record.getRequestStatus(),
                record.getErrorMessage(), record.getLatencyMs(),
                sections.explanation(), sections.alternatives(), sections.seeDoctor(), sections.emergency(),
                DISCLAIMER, fallback, record.getCreatedAt());
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
