package com.hnucm.allergy.symptom.dto;

import java.util.List;

/** 过敏症状分析结果（DEC-104）：确定性分诊级别 + 可能过敏原/药物 + 就诊建议 + 缺失信息。 */
public record SymptomAnalysisView(
        Long analysisId,
        String triageLevel,
        String triageReason,
        List<Trigger> suspectedTriggers,
        List<DrugTrigger> suspectedDrugs,
        Advice advice,
        List<String> missingInfo,
        String disclaimer,
        boolean llmUsed) {

    public record Trigger(String allergenName, double confidence, String basis) {
    }

    public record DrugTrigger(String drugName, double confidence, String basis) {
    }

    public record Advice(String department, String urgency, List<String> selfCare, List<String> redFlags) {
    }

    public SymptomAnalysisView withAnalysisId(Long id) {
        return new SymptomAnalysisView(id, triageLevel, triageReason, suspectedTriggers, suspectedDrugs,
                advice, missingInfo, disclaimer, llmUsed);
    }
}
