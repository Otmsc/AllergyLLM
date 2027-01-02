package com.allergyllm.platform.symptom.dto;

import java.util.List;

/**
 * 症状追问卡片（DEC-106）：由模型按需生成选择题，后端校验并补齐「不知道 / 说不清」。
 * 至多 2 轮、每轮至多 3 题；始终可跳过。
 */
public record SymptomClarifyView(
        Long clarifyId,
        String intro,
        int round,
        int maxRounds,
        boolean allowSkip,
        List<Question> questions) {

    public record Question(String id, String text, boolean multi, List<Option> options) {
    }

    public record Option(String id, String label) {
    }

    public SymptomClarifyView withClarifyId(Long id) {
        return new SymptomClarifyView(id, intro, round, maxRounds, allowSkip, questions);
    }
}
