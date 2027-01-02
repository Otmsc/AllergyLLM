package com.allergyllm.platform.symptom.dto;

import java.util.List;

/**
 * 过敏症状分析结果（DEC-106）。
 * - 线索不再输出百分比（模型不擅长估计概率），改为定性 likelihood：较可能 / 可能 / 需排除；
 * - limitations：信息不足时如实说明「缺少什么 → 无法判断什么 → 下次怎么做」，不可编造用户未提供的事实。
 */
public record SymptomAnalysisView(
        Long analysisId,
        String triageLevel,
        String triageReason,
        List<Trigger> suspectedTriggers,
        List<DrugTrigger> suspectedDrugs,
        Advice advice,
        List<String> missingInfo,
        List<Limitation> limitations,
        String disclaimer,
        boolean llmUsed) {

    public record Trigger(String allergenName, String likelihood, String basis) {
    }

    public record DrugTrigger(String drugName, String likelihood, String basis) {
    }

    public record Advice(String department, String urgency, List<String> selfCare, List<String> redFlags) {
    }

    /** 信息不足的如实说明：缺少什么 → 影响什么判断 → 下次建议怎么做。 */
    public record Limitation(String missing, String impact, String suggestion) {
    }

    public SymptomAnalysisView withAnalysisId(Long id) {
        return new SymptomAnalysisView(id, triageLevel, triageReason, suspectedTriggers, suspectedDrugs,
                advice, missingInfo, limitations, disclaimer, llmUsed);
    }
}
