package com.hnucm.allergy.symptom;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.llm.LlmReply;
import com.hnucm.allergy.llm.LlmService;
import com.hnucm.allergy.mapper.MedicationRecordMapper;
import com.hnucm.allergy.mapper.ProfileAllergyMapper;
import com.hnucm.allergy.mapper.SymptomAnalysisMapper;
import com.hnucm.allergy.profile.ProfileService;
import com.hnucm.allergy.profile.dto.AllergyView;
import com.hnucm.allergy.profile.dto.ProfileView;
import com.hnucm.allergy.symptom.SymptomAnalysis;
import com.hnucm.allergy.symptom.dto.SymptomAnalysisView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 过敏症状分析（DEC-104）：紧急短路、LLM 结构化解析、档案外推测标注与降级。 */
@ExtendWith(MockitoExtension.class)
class SymptomAnalysisServiceTest {

    @Mock
    SymptomAnalysisMapper symptomMapper;
    @Mock
    ProfileService profileService;
    @Mock
    ProfileAllergyMapper profileAllergyMapper;
    @Mock
    MedicationRecordMapper medicationRecordMapper;
    @Mock
    LlmService llmService;

    SymptomAnalysisService service;

    @BeforeEach
    void setUp() {
        service = new SymptomAnalysisService(symptomMapper, profileService, profileAllergyMapper,
                medicationRecordMapper, llmService, new ObjectMapper());
        lenient().when(profileService.listAccessible(7L)).thenReturn(List.of(
                new ProfileView(3L, 7L, "本人", "SELF", null, 1, 1, "OWNER")));
        lenient().when(profileService.get(7L, 3L)).thenReturn(
                new ProfileView(3L, 7L, "本人", "SELF", null, 1, 1, "OWNER"));
        lenient().when(profileService.listAllergies(7L, 3L)).thenReturn(List.of(
                new AllergyView(1L, 10L, "青霉素类", null, "HIGH", "CONFIRMED", "SELF", null, null)));
        lenient().when(medicationRecordMapper.selectList(any())).thenReturn(List.of());
        lenient().when(symptomMapper.insert(any(SymptomAnalysis.class))).thenReturn(1);
    }

    @Test
    void 症状为空时校验失败() {
        assertThatThrownBy(() -> service.analyze(7L, null, "  "))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先描述症状");
    }

    @Test
    void 呼吸困难直接紧急短且不调用LLM() {
        SymptomAnalysisView view = service.analyze(7L, null, "吃完药呼吸困难，嘴唇肿");

        assertThat(view.triageLevel()).isEqualTo("EMERGENCY");
        assertThat(view.triageReason()).contains("呼吸困难");
        assertThat(view.llmUsed()).isFalse();
        assertThat(view.advice().urgency()).contains("立即");
        assertThat(view.advice().selfCare().stream().anyMatch(s -> s.contains("120"))).isTrue();
        assertThat(view.suspectedTriggers()).anyMatch(t -> t.allergenName().equals("青霉素类"));
        verify(llmService, never()).chat(any());
    }

    @Test
    void LLM返回结构化JSON且档案外推测被标注() throws Exception {
        when(llmService.available()).thenReturn(true);
        when(llmService.chat(any())).thenReturn(new LlmReply("""
                {"triageLevel":"URGENT","suspectedTriggers":[
                  {"allergenName":"青霉素类","confidence":0.8,"basis":"档案中有青霉素过敏"},
                  {"allergenName":"头孢菌素类","confidence":0.5,"basis":"同类药物可能交叉"}
                ],"suspectedDrugs":[{"drugName":"阿莫西林胶囊","confidence":0.7,"basis":"近期服用"}],
                "advice":{"department":"变态反应科","urgency":"24 小时内就诊","selfCare":["记录症状时间"],"redFlags":["呼吸困难"]},
                "missingInfo":["症状出现时间"]}""", "stop", "deepseek-chat"));

        SymptomAnalysisView view = service.analyze(7L, null, "昨天吃完阿莫西林身上起疹子很痒");

        assertThat(view.llmUsed()).isTrue();
        assertThat(view.triageLevel()).isEqualTo("URGENT");
        assertThat(view.suspectedTriggers().get(0).basis()).doesNotContain("仅根据描述推测");
        assertThat(view.suspectedTriggers().get(1).basis()).contains("仅根据描述推测");
        assertThat(view.suspectedDrugs().get(0).basis()).contains("不在近 30 天用药记录中");
        assertThat(view.disclaimer()).contains("不构成诊断");
    }

    @Test
    void LLM输出非JSON时降级为模板且不抛异常() throws Exception {
        when(llmService.available()).thenReturn(true);
        when(llmService.chat(any())).thenReturn(new LlmReply("抱歉，我无法判断", "stop", "deepseek-chat"));

        SymptomAnalysisView view = service.analyze(7L, null, "身上起了红疹很痒");

        assertThat(view.llmUsed()).isFalse();
        assertThat(view.triageLevel()).isEqualTo("ROUTINE");
        assertThat(view.advice().department()).isNotBlank();
        assertThat(view.disclaimer()).contains("不构成诊断");
    }

    @Test
    void 未配置LLM时模板降级并保留档案线索() {
        when(llmService.available()).thenReturn(false);

        SymptomAnalysisView view = service.analyze(7L, null, "身上起了红疹很痒");

        assertThat(view.llmUsed()).isFalse();
        assertThat(view.suspectedTriggers()).anyMatch(t -> t.allergenName().equals("青霉素类"));
        assertThat(view.triageLevel()).isEqualTo("ROUTINE");
    }
}
