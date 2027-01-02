package com.allergyllm.platform.symptom;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.security.SecurityUtils;
import com.allergyllm.platform.symptom.dto.SymptomAnalysisView;
import com.allergyllm.platform.symptom.dto.SymptomRequest;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 过敏症状分析（DEC-104）：描述症状 → 分诊级别 + 可能过敏原/药物 + 就诊建议。 */
@RestController
@RequestMapping("/api/symptom-analysis")
public class SymptomController {

    private final SymptomAnalysisService service;

    public SymptomController(SymptomAnalysisService service) {
        this.service = service;
    }

    @Operation(summary = "分析过敏症状，给出分诊级别、可能过敏原与就诊建议（非诊断）")
    @PostMapping
    public ApiResponse<SymptomAnalysisView> analyze(@Valid @RequestBody SymptomRequest request) {
        return ApiResponse.ok(service.analyze(SecurityUtils.currentUser().userId(),
                request.profileId(), request.symptomText()));
    }
}
