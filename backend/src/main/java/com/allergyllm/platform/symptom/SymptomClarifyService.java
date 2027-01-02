package com.allergyllm.platform.symptom;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.agent.AgentPendingClarify;
import com.allergyllm.platform.mapper.AgentPendingClarifyMapper;
import com.allergyllm.platform.symptom.dto.SymptomClarifyView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 症状追问待回答状态（DEC-106）：一次会话只保留最新一条，30 分钟有效；
 * 用户回答后合并为「既往问答」，由 {@link SymptomAnalysisService} 继续处理。
 */
@Service
public class SymptomClarifyService {

    private static final Logger log = LoggerFactory.getLogger(SymptomClarifyService.class);
    public static final String KIND_SYMPTOM = "SYMPTOM";
    private static final int TTL_MINUTES = 30;

    private final AgentPendingClarifyMapper mapper;
    private final ObjectMapper objectMapper;

    public SymptomClarifyService(AgentPendingClarifyMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    /** 一条待回答追问的上下文（存 payload_json）。 */
    public record PendingPayload(String symptomText, Long drugId, String drugName, Long profileId,
                                 int round, List<PriorQaJson> priorQa,
                                 List<SymptomClarifyView.Question> questions) {
    }

    public record PriorQaJson(String question, String answer) {
    }

    /** 前端回传的澄清回答；answers 为空表示用户选择「跳过，直接分析」。 */
    public record ClarifyAnswer(Long clarifyId, List<Answer> answers) {
    }

    public record Answer(String questionId, String optionId) {
    }

    public AgentPendingClarify findActive(Long userId, Long conversationId) {
        if (userId == null || conversationId == null) {
            return null;
        }
        return mapper.selectOne(Wrappers.<AgentPendingClarify>lambdaQuery()
                .eq(AgentPendingClarify::getConversationId, conversationId)
                .eq(AgentPendingClarify::getUserId, userId)
                .eq(AgentPendingClarify::getKind, KIND_SYMPTOM)
                .gt(AgentPendingClarify::getExpiresAt, LocalDateTime.now())
                .orderByDesc(AgentPendingClarify::getClarifyId)
                .last("LIMIT 1"));
    }

    public void clear(Long userId, Long conversationId) {
        if (userId == null || conversationId == null) {
            return;
        }
        try {
            mapper.delete(Wrappers.<AgentPendingClarify>lambdaQuery()
                    .eq(AgentPendingClarify::getConversationId, conversationId)
                    .eq(AgentPendingClarify::getUserId, userId)
                    .eq(AgentPendingClarify::getKind, KIND_SYMPTOM));
        } catch (Exception ex) {
            log.warn("清理待回答追问失败: {}", ex.getMessage());
        }
    }

    public Long save(Long userId, Long conversationId, PendingPayload payload) {
        clear(userId, conversationId);
        AgentPendingClarify row = new AgentPendingClarify();
        row.setConversationId(conversationId);
        row.setUserId(userId);
        row.setKind(KIND_SYMPTOM);
        row.setRoundNo(Math.max(1, payload.round()));
        try {
            row.setPayloadJson(objectMapper.writeValueAsString(payload));
        } catch (Exception ex) {
            throw new IllegalStateException("追问状态序列化失败", ex);
        }
        row.setExpiresAt(LocalDateTime.now().plusMinutes(TTL_MINUTES));
        row.setCreatedAt(LocalDateTime.now());
        mapper.insert(row);
        return row.getClarifyId();
    }

    public PendingPayload payload(AgentPendingClarify row) {
        if (row == null || row.getPayloadJson() == null) {
            return null;
        }
        try {
            return objectMapper.readValue(row.getPayloadJson(), PendingPayload.class);
        } catch (Exception ex) {
            log.warn("追问状态解析失败: {}", ex.getMessage());
            return null;
        }
    }

    /** 解析前端回传的 clarify JSON（可为 null / 非法）。 */
    public ClarifyAnswer parseAnswer(String clarifyJson) {
        if (clarifyJson == null || clarifyJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(clarifyJson, ClarifyAnswer.class);
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * 把用户点选的答案映射为「问题 → 答案文案」，未知的 questionId/optionId 直接丢弃（防伪造）。
     * answers 为空或全部无效 → 返回空列表（调用方据此判定为「跳过」）。
     */
    public List<PriorQaJson> mapAnswers(List<SymptomClarifyView.Question> questions, List<Answer> answers) {
        List<PriorQaJson> result = new ArrayList<>();
        if (questions == null || answers == null || answers.isEmpty()) {
            return result;
        }
        Map<String, SymptomClarifyView.Question> byId = new LinkedHashMap<>();
        for (SymptomClarifyView.Question q : questions) {
            byId.put(q.id(), q);
        }
        Map<String, List<String>> pickedIds = new LinkedHashMap<>();
        for (Answer answer : answers) {
            if (answer == null || answer.questionId() == null || answer.optionId() == null) continue;
            SymptomClarifyView.Question q = byId.get(answer.questionId());
            if (q == null) continue;
            boolean exists = q.options().stream().anyMatch(o -> o.id().equals(answer.optionId()));
            if (!exists) continue;
            List<String> ids = pickedIds.computeIfAbsent(q.id(), k -> new ArrayList<>());
            if (!q.multi() && !ids.isEmpty()) {
                continue; // 单选题只取第一个有效答案
            }
            if (!ids.contains(answer.optionId())) ids.add(answer.optionId());
        }
        for (Map.Entry<String, List<String>> entry : pickedIds.entrySet()) {
            SymptomClarifyView.Question q = byId.get(entry.getKey());
            List<String> ids = entry.getValue();
            // DEC-107：「不知道 / 没有」与具体症状互斥；若异常同时提交，只保留先出现的特殊选项
            String special = ids.stream().filter(id -> "unknown".equals(id) || "none".equals(id)).findFirst().orElse(null);
            if (special != null) {
                ids = List.of(special);
            }
            List<String> labels = new ArrayList<>();
            for (String id : ids) {
                q.options().stream()
                        .filter(o -> o.id().equals(id))
                        .map(SymptomClarifyView.Option::label)
                        .findFirst().ifPresent(labels::add);
            }
            if (!labels.isEmpty()) {
                result.add(new PriorQaJson(q.text(), String.join("、", labels)));
            }
        }
        return result;
    }

    /** 从 pending 行读取时把 payload 的 priorQa 转成服务用的 PriorQa 列表（避免外部依赖内部类型）。 */
    public static List<SymptomAnalysisService.PriorQa> toServiceQa(List<PriorQaJson> list) {
        if (list == null) return List.of();
        return list.stream()
                .map(item -> new SymptomAnalysisService.PriorQa(item.question(), item.answer()))
                .toList();
    }
}
