package com.allergyllm.platform.symptom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.llm.LlmReply;
import com.allergyllm.platform.llm.LlmService;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.MedicationRecordMapper;
import com.allergyllm.platform.mapper.ProfileAllergyMapper;
import com.allergyllm.platform.mapper.SymptomAnalysisMapper;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.AllergyView;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.symptom.dto.SymptomAnalysisView;
import com.allergyllm.platform.symptom.dto.SymptomClarifyView;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 过敏症状分析（DEC-106）：模型按需追问（CLARIFY）/ 直接分析（ANALYZE）、硬约束兜底、
 * 信息不足如实说明（limitations）、定性档位（无百分比）。
 */
@ExtendWith(MockitoExtension.class)
class SymptomAnalysisServiceTest {

    @Mock SymptomAnalysisMapper symptomMapper;
    @Mock ProfileService profileService;
    @Mock ProfileAllergyMapper profileAllergyMapper;
    @Mock MedicationRecordMapper medicationRecordMapper;
    @Mock DrugMapper drugMapper;
    @Mock DrugIngredientMapper drugIngredientMapper;
    @Mock IngredientMapper ingredientMapper;
    @Mock LlmService llmService;

    SymptomAnalysisService service;
    ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        service = new SymptomAnalysisService(symptomMapper, profileService, profileAllergyMapper,
                medicationRecordMapper, drugMapper, drugIngredientMapper, ingredientMapper,
                llmService, objectMapper);
        lenient().when(profileService.listAccessible(7L)).thenReturn(List.of(
                new ProfileView(3L, 7L, "本人", "SELF", null, 1, 1, "OWNER")));
        lenient().when(profileService.get(7L, 3L)).thenReturn(
                new ProfileView(3L, 7L, "本人", "SELF", null, 1, 1, "OWNER"));
        lenient().when(profileService.listAllergies(7L, 3L)).thenReturn(List.of(
                new AllergyView(1L, 10L, "青霉素类", null, "HIGH", "CONFIRMED", "SELF", null, null)));
        lenient().when(medicationRecordMapper.selectList(any())).thenReturn(List.of());
        lenient().when(symptomMapper.insert(any(SymptomAnalysis.class))).thenReturn(1);
        lenient().when(drugMapper.selectById(any())).thenReturn(null);
        lenient().when(drugIngredientMapper.selectList(any())).thenReturn(List.of());
    }

    private LlmReply reply(String json) {
        return new LlmReply(json, "stop", "deepseek-chat");
    }

    @Test
    void 症状为空时校验失败() {
        assertThatThrownBy(() -> service.analyze(7L, null, "  "))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先描述症状");
    }

    @Test
    void 呼吸困难直接紧急短路且不调用LLM不追问() {
        SymptomAnalysisService.FlowOutcome out = service.analyzeOrClarify(7L, null, null, "阿莫西林胶囊",
                "吃完药呼吸困难，嘴唇肿", List.of(), 1, 2, false);

        assertThat(out.clarify()).isNull();
        SymptomAnalysisView view = out.analysis();
        assertThat(view.triageLevel()).isEqualTo("EMERGENCY");
        assertThat(view.triageReason()).contains("呼吸困难");
        assertThat(view.llmUsed()).isFalse();
        assertThat(view.advice().urgency()).contains("120");
        assertThat(view.suspectedDrugs().get(0).drugName()).isEqualTo("阿莫西林胶囊");
        assertThat(view.suspectedDrugs().get(0).likelihood()).isEqualTo("较可能");
        verify(llmService, never()).chat(any());
    }

    @Test
    void 模型可自主决定先追问_题目受硬约束且必含不知道() {
        when(llmService.available()).thenReturn(true);
        when(llmService.chat(any())).thenReturn(reply("""
                {"action":"CLARIFY","intro":"为了判断是否与药物有关，先确认几件事",
                 "questions":[
                   {"id":"q1","text":"这些红点是什么时候出现的？","multi":false,"options":[
                     {"id":"a","label":"服药后 30 分钟内"},{"id":"b","label":"半小时到 2 小时"}]},
                   {"id":"q2","text":"范围到哪了？","multi":false,"options":[
                     {"id":"a","label":"只在脸上"},{"id":"b","label":"扩散到全身"}]},
                   {"id":"q3","text":"伴随表现？","multi":true,"options":[
                     {"id":"a","label":"有点痒"},{"id":"b","label":"建议服用抗过敏药"},{"id":"c","label":"嘴唇肿"}]},
                   {"id":"q4","text":"这是第四题应该被截断","multi":false,"options":[{"id":"a","label":"是"}]}
                 ]}"""));

        SymptomAnalysisService.FlowOutcome out = service.analyzeOrClarify(7L, null, 100L, "阿莫西林胶囊",
                "脸上起红豆", List.of(), 1, 2, false);

        assertThat(out.analysis()).isNull();
        SymptomClarifyView clarify = out.clarify();
        assertThat(clarify).isNotNull();
        assertThat(clarify.round()).isEqualTo(1);
        assertThat(clarify.maxRounds()).isEqualTo(2);
        assertThat(clarify.allowSkip()).isTrue();
        // 硬约束：最多 3 题
        assertThat(clarify.questions()).hasSize(3);
        // 硬约束：每题必含「不知道 / 说不清」（模型没给 → 代码补齐）
        assertThat(clarify.questions()).allSatisfy(q ->
                assertThat(q.options()).anyMatch(o -> "unknown".equals(o.id()) && o.label().contains("不知道")));
        // 硬约束：选项不得是用药建议
        assertThat(clarify.questions().get(2).options())
                .noneMatch(o -> o.label().contains("建议服用"));
        // 第三题 multi 保留
        assertThat(clarify.questions().get(2).multi()).isTrue();
        // 追问结果不落症状分析表
        verify(symptomMapper, never()).insert(any(SymptomAnalysis.class));
    }

    @Test
    void 超过轮次上限仍返回追问时强制分析_不再出题() {
        when(llmService.available()).thenReturn(true);
        when(llmService.chat(any()))
                .thenReturn(reply("{\"action\":\"CLARIFY\",\"questions\":[{\"text\":\"还要问吗\",\"options\":[{\"label\":\"要\"}]}]}"))
                .thenReturn(reply("""
                        {"action":"ANALYZE","triageLevel":"ROUTINE",
                         "suspectedTriggers":[{"allergenName":"青霉素类","likelihood":"较可能","basis":"档案中有记录"}],
                         "suspectedDrugs":[{"drugName":"阿莫西林胶囊","likelihood":"可能","basis":"服药后出现"}],
                         "advice":{"department":"皮肤科","urgency":"数日内就诊","selfCare":["记录时间"],"redFlags":["呼吸困难"]},
                         "missingInfo":["症状出现时间"],
                         "limitations":[{"missing":"服药与症状的时间间隔","impact":"无法判断是否为速发型反应","suggestion":"下次服药后记录服药时间与症状出现时间"}]}"""));

        SymptomAnalysisService.FlowOutcome out = service.analyzeOrClarify(7L, null, null, "阿莫西林胶囊",
                "脸上起红疹", List.of(new SymptomAnalysisService.PriorQa("范围到哪了？", "只在脸上")),
                3, 2, false);

        assertThat(out.clarify()).isNull();
        assertThat(out.analysis()).isNotNull();
        assertThat(out.analysis().triageLevel()).isEqualTo("ROUTINE");
        // 第二次调用时 allowClarify 已被强制为 false
        verify(llmService, times(2)).chat(any());
    }

    @Test
    void 用户跳过且模型未写局限时由代码兜底如实说明() {
        when(llmService.available()).thenReturn(true);
        when(llmService.chat(any())).thenReturn(reply("""
                {"action":"ANALYZE","triageLevel":"ROUTINE",
                 "suspectedTriggers":[{"allergenName":"青霉素类","likelihood":"可能","basis":"档案中有记录"}],
                 "suspectedDrugs":[{"drugName":"阿莫西林胶囊","likelihood":"可能","basis":"服药后出现"}],
                 "advice":{"department":"皮肤科","urgency":"数日内就诊","selfCare":["观察"],"redFlags":["呼吸困难"]},
                 "missingInfo":["服药与症状出现的时间间隔"]}"""));

        SymptomAnalysisService.FlowOutcome out = service.analyzeOrClarify(7L, null, null, "阿莫西林胶囊",
                "脸上起红疹", List.of(), 2, 2, true);

        SymptomAnalysisView view = out.analysis();
        assertThat(view.limitations()).isNotEmpty();
        assertThat(view.limitations().get(0).missing()).contains("时间间隔");
        assertThat(view.limitations().get(0).impact()).isNotBlank();
        assertThat(view.limitations().get(0).suggestion()).isNotBlank();
        // 未被告知「不知道」的条目不会编造进 suspectedTriggers 之外的结论字段
        assertThat(view.triageReason()).contains("未出现呼吸困难");
    }

    @Test
    void 分析结果使用定性档位_档案外线索加推测标注_缺药时自动补入待排除() {
        when(llmService.available()).thenReturn(true);
        when(llmService.chat(any())).thenReturn(reply("""
                {"action":"ANALYZE","triageLevel":"URGENT",
                 "suspectedTriggers":[
                   {"allergenName":"青霉素类","likelihood":"较可能","basis":"档案中有青霉素过敏"},
                   {"allergenName":"头孢菌素类","likelihood":"可能","basis":"同类药物可能交叉"}
                 ],
                 "suspectedDrugs":[{"drugName":"某种感冒药","likelihood":"需排除","basis":"用户提到"}],
                 "advice":{"department":"皮肤科","urgency":"24 小时内就诊","selfCare":["记录"],"redFlags":["呼吸困难"]},
                 "missingInfo":["皮疹范围"],
                 "limitations":[]}"""));

        SymptomAnalysisService.FlowOutcome out = service.analyzeOrClarify(7L, null, null, "阿莫西林胶囊",
                "吃了阿莫西林后全身起疹子", List.of(), 1, 2, true);

        SymptomAnalysisView view = out.analysis();
        assertThat(view.triageLevel()).isEqualTo("URGENT");
        assertThat(view.suspectedTriggers()).hasSize(2);
        // 档案外推测标注
        assertThat(view.suspectedTriggers().get(0).basis()).doesNotContain("仅根据描述推测");
        assertThat(view.suspectedTriggers().get(1).basis()).contains("仅根据描述推测");
        // 定性档位，不是数字
        assertThat(view.suspectedTriggers().get(0).likelihood()).isEqualTo("较可能");
        // 用户确认的药品必须出现在可疑药物第一位
        assertThat(view.suspectedDrugs().get(0).drugName()).isEqualTo("阿莫西林胶囊");
        assertThat(view.suspectedDrugs().get(0).likelihood()).isEqualTo("需排除");
    }

    @Test
    void 未配置LLM时模板降级并如实说明局限() {
        when(llmService.available()).thenReturn(false);

        SymptomAnalysisService.FlowOutcome out = service.analyzeOrClarify(7L, null, null, "阿莫西林胶囊",
                "身上起了红疹很痒", List.of(), 1, 2, false);

        assertThat(out.clarify()).isNull();
        SymptomAnalysisView view = out.analysis();
        assertThat(view.llmUsed()).isFalse();
        assertThat(view.triageLevel()).isEqualTo("ROUTINE");
        assertThat(view.limitations()).isNotEmpty();
        assertThat(view.suspectedDrugs().get(0).drugName()).isEqualTo("阿莫西林胶囊");
    }

    @Test
    void LLM输出非JSON时降级为模板且不抛异常() {
        when(llmService.available()).thenReturn(true);
        when(llmService.chat(any())).thenReturn(reply("抱歉，我无法判断"));

        SymptomAnalysisService.FlowOutcome out = service.analyzeOrClarify(7L, null, null, "阿莫西林胶囊",
                "身上起了红疹很痒", List.of(), 1, 2, false);

        assertThat(out.analysis().llmUsed()).isFalse();
        assertThat(out.analysis().triageLevel()).isEqualTo("ROUTINE");
        assertThat(out.analysis().limitations()).isNotEmpty();
    }

    @Test
    void 题目全部不合法时转强制分析() throws Exception {
        when(llmService.available()).thenReturn(true);
        when(llmService.chat(any()))
                .thenReturn(reply("{\"action\":\"CLARIFY\",\"questions\":[{\"text\":\"建议服用什么药？\",\"options\":[{\"label\":\"建议服用抗过敏药\"}]}]}"))
                .thenReturn(reply("""
                        {"action":"ANALYZE","triageLevel":"ROUTINE",
                         "suspectedTriggers":[],"suspectedDrugs":[],
                         "advice":{"department":"皮肤科","urgency":"必要时就诊","selfCare":["观察"],"redFlags":["呼吸困难"]},
                         "missingInfo":[]}"""));

        SymptomAnalysisService.FlowOutcome out = service.analyzeOrClarify(7L, null, null, "阿莫西林胶囊",
                "脸上有点痒", List.of(), 1, 2, false);

        assertThat(out.clarify()).isNull();
        assertThat(out.analysis()).isNotNull();
    }

    @Test
    void 归一化题目_是否类与多选题自动补齐否定选项() throws Exception {
        String json = """
                {"action":"CLARIFY","questions":[
                  {"text":"这些红点是什么时候出现的？","multi":false,"options":[{"label":"服药后 30 分钟内"},{"label":"1 小时后"}]},
                  {"text":"身体其他部位有没有类似红点？","multi":false,"options":[{"label":"只有脸上有"},{"label":"手臂也有"},{"label":"不知道"}]},
                  {"text":"现在还有哪些伴随表现？","multi":true,"options":[{"label":"有点痒"},{"label":"嘴唇肿"}]}
                ]}""";
        JsonNode root = objectMapper.readTree(json);

        List<SymptomClarifyView.Question> questions = service.normalizeQuestions(root, 1);

        assertThat(questions).hasSize(3);
        // 「多久出现」不是是否类题，只补 unknown，不补「没有」
        assertThat(questions.get(0).options()).extracting(SymptomClarifyView.Option::id)
                .containsExactly("q1_o1", "q1_o2", "unknown");
        // 是否类单题：代码补「没有」，放在 unknown 之前
        assertThat(questions.get(1).options()).extracting(SymptomClarifyView.Option::id)
                .containsExactly("q1_o1", "q1_o2", "none", "unknown");
        assertThat(questions.get(1).options()).filteredOn(o -> o.id().equals("none"))
                .extracting(SymptomClarifyView.Option::label).containsExactly("没有");
        // 多选题：代码补「以上都没有」
        assertThat(questions.get(2).options()).extracting(SymptomClarifyView.Option::id)
                .containsExactly("q1_o1", "q1_o2", "none", "unknown");
        assertThat(questions.get(2).options()).filteredOn(o -> o.id().equals("none"))
                .extracting(SymptomClarifyView.Option::label).containsExactly("以上都没有");
    }

    @Test
    void 归一化题目_模型给出的没有类选项归一为none不重复补() throws Exception {
        String json = """
                {"action":"CLARIFY","questions":[
                  {"text":"除了脸上，其他部位还有红点吗？","multi":false,"options":[
                    {"label":"只有脸上有"},{"label":"没有其他症状"},{"label":"不知道 / 说不清"}]},
                  {"text":"身体还有其他不适吗？","multi":true,"options":[
                    {"id":"none","label":"以上都没有"},{"label":"有点痒"},{"id":"unknown","label":"不知道 / 说不清"}]}
                ]}""";
        JsonNode root = objectMapper.readTree(json);

        List<SymptomClarifyView.Question> questions = service.normalizeQuestions(root, 1);

        assertThat(questions).hasSize(2);
        assertThat(questions.get(0).options()).filteredOn(o -> o.id().equals("none"))
                .extracting(SymptomClarifyView.Option::label).containsExactly("没有其他症状");
        assertThat(questions.get(1).options()).filteredOn(o -> o.id().equals("none")).hasSize(1);
        assertThat(questions.get(1).options()).extracting(SymptomClarifyView.Option::id)
                .containsExactly("q1_o1", "none", "unknown");
    }

    @Test
    void 归一化题目_空选项与重复题被丢弃() throws Exception {
        String json = """
                {"action":"CLARIFY","questions":[
                  {"text":"","options":[{"label":"甲"}]},
                  {"text":"问题一","options":[{"label":""}]},
                  {"text":"问题二","options":[{"label":"选项A"},{"label":"选项A"},{"label":"不知道"}]},
                  {"text":"问题二","options":[{"label":"重复题"}]}
                ]}""";
        JsonNode root = objectMapper.readTree(json);

        List<SymptomClarifyView.Question> questions = service.normalizeQuestions(root, 1);

        assertThat(questions).hasSize(1);
        assertThat(questions.get(0).text()).isEqualTo("问题二");
        assertThat(questions.get(0).options()).hasSize(2);
        assertThat(questions.get(0).options()).anyMatch(o -> o.id().equals("unknown"));
    }
}
