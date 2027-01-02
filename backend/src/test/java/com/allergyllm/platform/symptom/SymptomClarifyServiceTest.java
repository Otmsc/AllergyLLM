package com.allergyllm.platform.symptom;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.mapper.AgentPendingClarifyMapper;
import com.allergyllm.platform.symptom.dto.SymptomClarifyView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 症状追问状态（DEC-106）：回答映射、防伪造、非法 JSON 容错。 */
@ExtendWith(MockitoExtension.class)
class SymptomClarifyServiceTest {

    @Mock AgentPendingClarifyMapper mapper;

    SymptomClarifyService service;

    @BeforeEach
    void setUp() {
        service = new SymptomClarifyService(mapper, new ObjectMapper());
    }

    private List<SymptomClarifyView.Question> questions() {
        return List.of(
                new SymptomClarifyView.Question("q1_1", "多久出现的？", false, List.of(
                        new SymptomClarifyView.Option("q1_o1", "服药后 30 分钟内"),
                        new SymptomClarifyView.Option("unknown", "不知道 / 说不清"))),
                new SymptomClarifyView.Question("q1_2", "还有哪些表现？", true, List.of(
                        new SymptomClarifyView.Option("q2_o1", "有点痒"),
                        new SymptomClarifyView.Option("q2_o2", "嘴唇肿"),
                        new SymptomClarifyView.Option("unknown", "不知道 / 说不清"))));
    }

    @Test
    void 单选取第一个有效答案并映射为文案() {
        List<SymptomClarifyService.PriorQaJson> result = service.mapAnswers(questions(), List.of(
                new SymptomClarifyService.Answer("q1_1", "q1_o1"),
                new SymptomClarifyService.Answer("q1_1", "unknown")));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).question()).isEqualTo("多久出现的？");
        assertThat(result.get(0).answer()).isEqualTo("服药后 30 分钟内");
    }

    @Test
    void 多选合并多个选项() {
        List<SymptomClarifyService.PriorQaJson> result = service.mapAnswers(questions(), List.of(
                new SymptomClarifyService.Answer("q1_2", "q2_o1"),
                new SymptomClarifyService.Answer("q1_2", "q2_o2")));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).answer()).isEqualTo("有点痒、嘴唇肿");
    }

    @Test
    void 伪造或未知的题目与选项被忽略() {
        List<SymptomClarifyService.PriorQaJson> result = service.mapAnswers(questions(), List.of(
                new SymptomClarifyService.Answer("q_999", "q1_o1"),
                new SymptomClarifyService.Answer("q1_1", "not_an_option")));
        assertThat(result).isEmpty();
    }

    @Test
    void 跳过或空答案返回空列表() {
        assertThat(service.mapAnswers(questions(), List.of())).isEmpty();
        assertThat(service.mapAnswers(questions(), null)).isEmpty();
    }

    @Test
    void 用户选择不知道也作为有效回答记录() {
        List<SymptomClarifyService.PriorQaJson> result = service.mapAnswers(questions(), List.of(
                new SymptomClarifyService.Answer("q1_1", "unknown")));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).answer()).contains("不知道");
    }

    @Test
    void 选择没有作为阴性回答记录并与多选其他项互斥() {
        List<SymptomClarifyView.Question> qs = List.of(
                new SymptomClarifyView.Question("q1_1", "还有其他不适吗？", true, List.of(
                        new SymptomClarifyView.Option("o1", "有点痒"),
                        new SymptomClarifyView.Option("none", "以上都没有"),
                        new SymptomClarifyView.Option("unknown", "不知道 / 说不清"))));
        // 只选「以上都没有」
        List<SymptomClarifyService.PriorQaJson> onlyNone = service.mapAnswers(qs, List.of(
                new SymptomClarifyService.Answer("q1_1", "none")));
        assertThat(onlyNone).hasSize(1);
        assertThat(onlyNone.get(0).answer()).isEqualTo("以上都没有");
        // 异常同时提交 none 与其他项 → 只保留否定项
        List<SymptomClarifyService.PriorQaJson> mixed = service.mapAnswers(qs, List.of(
                new SymptomClarifyService.Answer("q1_1", "o1"),
                new SymptomClarifyService.Answer("q1_1", "none")));
        assertThat(mixed).hasSize(1);
        assertThat(mixed.get(0).answer()).isEqualTo("以上都没有");
    }

    @Test
    void 解析前端clarifyJSON并对非法内容容错() {
        SymptomClarifyService.ClarifyAnswer answer = service.parseAnswer(
                "{\"clarifyId\":12,\"answers\":[{\"questionId\":\"q1_1\",\"optionId\":\"q1_o1\"}]}");
        assertThat(answer).isNotNull();
        assertThat(answer.clarifyId()).isEqualTo(12L);
        assertThat(answer.answers()).hasSize(1);

        assertThat(service.parseAnswer(null)).isNull();
        assertThat(service.parseAnswer("not-json")).isNull();
    }
}
