package com.allergyllm.platform.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.ai.dto.AiAdviceView;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.AiAdviceRecordMapper;
import com.allergyllm.platform.screening.ScreeningService;
import com.allergyllm.platform.screening.dto.ScreeningDetailView;
import com.allergyllm.platform.screening.dto.ScreeningView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiAdviceServiceTest {

    @Mock private ScreeningService screeningService;
    @Mock private AiAdviceRecordMapper adviceMapper;
    @Mock(lenient = true) private OpenAiCompatibleProvider openAiProvider;

    private ObjectMapper objectMapper;
    private TemplateAdviceProvider templateProvider;
    private AiAdviceService aiAdviceService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        templateProvider = new TemplateAdviceProvider(objectMapper);
        aiAdviceService = new AiAdviceService(screeningService, adviceMapper, templateProvider,
                openAiProvider, objectMapper);
    }

    private ScreeningView screening(String drug, String status, String risk, int matched,
                                    String summary, List<ScreeningDetailView> details) {
        return new ScreeningView(100L, 7L, "测试档案", 2L, 12L, drug, drug, "某制药", "0.25g", "v1",
                status, risk, matched, summary, LocalDateTime.now(), details, List.of(), "tester", "OWNER");
    }

    private ScreeningDetailView hit(String ingredient, String allergen, String type) {
        return new ScreeningDetailView(1L, ingredient, "ACTIVE", allergen, "皮疹（HIGH，CONFIRMED）",
                "青霉素类结构相似", "说明书", "HIT", type, "成分与过敏原在已审核规则中匹配",
                "HIGH", "CONFIRMED", null, null, null);
    }

    @Test
    void generateShouldUseTemplateWhenExternalUnavailable() {
        when(openAiProvider.available()).thenReturn(false);
        when(screeningService.get(2L, 100L)).thenReturn(screening("阿莫西林胶囊", "MATCHED", "HIGH", 1,
                "检测到高风险关联", List.of(hit("阿莫西林", "青霉素类", "DIRECT"))));

        AiAdviceView view = aiAdviceService.generate(2L, 100L);

        assertThat(view.provider()).isEqualTo(TemplateAdviceProvider.NAME);
        assertThat(view.requestStatus()).isEqualTo("SUCCESS");
        assertThat(view.fallbackUsed()).isFalse();
        assertThat(view.explanation()).contains("阿莫西林").contains("青霉素类");
        assertThat(view.alternatives()).contains("不推荐具体替代药品");
        assertThat(view.seeDoctor()).contains("高风险");
        assertThat(view.emergency()).contains("120");
        assertThat(view.disclaimer()).contains("不构成诊断或处方");

        ArgumentCaptor<AiAdviceRecord> captor = ArgumentCaptor.forClass(AiAdviceRecord.class);
        verify(adviceMapper).insert(captor.capture());
        AiAdviceRecord saved = captor.getValue();
        assertThat(saved.getScreeningId()).isEqualTo(100L);
        assertThat(saved.getPromptVersion()).isEqualTo(AiAdviceService.PROMPT_VERSION);
        assertThat(saved.getInputSummary()).contains("药品=阿莫西林胶囊").doesNotContain("测试档案");
        assertThat(saved.getLatencyMs()).isNotNull();
    }

    @Test
    void generateShouldUseExternalProviderWhenConfigured() {
        when(openAiProvider.available()).thenReturn(true);
        when(openAiProvider.name()).thenReturn(OpenAiCompatibleProvider.NAME);
        when(openAiProvider.model()).thenReturn("gpt-4o-mini");
        AdviceSections sections = new AdviceSections("解释内容", "替代方向", "就医提醒", "应急处理");
        when(openAiProvider.generate(any()))
                .thenReturn(new AiAdviceProvider.AdviceResult(sections, "{\"explanation\":\"解释内容\"}", 12, 34));
        when(screeningService.get(2L, 100L)).thenReturn(screening("阿莫西林胶囊", "MATCHED", "HIGH", 1,
                "检测到高风险关联", List.of(hit("阿莫西林", "青霉素类", "DIRECT"))));

        AiAdviceView view = aiAdviceService.generate(2L, 100L);

        assertThat(view.provider()).isEqualTo(OpenAiCompatibleProvider.NAME);
        assertThat(view.modelName()).isEqualTo("gpt-4o-mini");
        assertThat(view.requestStatus()).isEqualTo("SUCCESS");
        assertThat(view.explanation()).isEqualTo("解释内容");

        ArgumentCaptor<AiAdviceRecord> captor = ArgumentCaptor.forClass(AiAdviceRecord.class);
        verify(adviceMapper).insert(captor.capture());
        assertThat(captor.getValue().getPromptTokens()).isEqualTo(12);
        assertThat(captor.getValue().getCompletionTokens()).isEqualTo(34);
    }

    @Test
    void generateShouldFallbackToTemplateWhenExternalFails() {
        when(openAiProvider.available()).thenReturn(true);
        when(openAiProvider.generate(any())).thenThrow(new IllegalStateException("模型调用失败：timeout"));
        when(screeningService.get(2L, 100L)).thenReturn(screening("阿莫西林胶囊", "MATCHED", "HIGH", 1,
                "检测到高风险关联", List.of(hit("阿莫西林", "青霉素类", "DIRECT"))));

        AiAdviceView view = aiAdviceService.generate(2L, 100L);

        assertThat(view.requestStatus()).isEqualTo("FAILED");
        assertThat(view.fallbackUsed()).isTrue();
        assertThat(view.provider()).isEqualTo(TemplateAdviceProvider.NAME);
        assertThat(view.errorMessage()).contains("timeout");
        assertThat(view.explanation()).isNotBlank();
        assertThat(view.emergency()).isNotBlank();
    }

    @Test
    void generateShouldNotPersistWhenAccessDenied() {
        doThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问该档案"))
                .when(screeningService).get(99L, 100L);

        assertThatThrownBy(() -> aiAdviceService.generate(99L, 100L))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        verify(adviceMapper, never()).insert(any(AiAdviceRecord.class));
    }

    @Test
    void latestShouldReturnNullWhenNoRecord() {
        when(screeningService.get(2L, 100L)).thenReturn(screening("阿莫西林胶囊", "MATCHED", "HIGH", 1,
                "检测到高风险关联", List.of(hit("阿莫西林", "青霉素类", "DIRECT"))));
        when(adviceMapper.selectOne(any())).thenReturn(null);

        assertThat(aiAdviceService.latest(2L, 100L)).isNull();
    }

    @Test
    void latestShouldParseStoredSections() {
        when(screeningService.get(2L, 100L)).thenReturn(screening("阿莫西林胶囊", "MATCHED", "HIGH", 1,
                "检测到高风险关联", List.of(hit("阿莫西林", "青霉素类", "DIRECT"))));
        AiAdviceRecord record = new AiAdviceRecord();
        record.setAdviceId(5L);
        record.setScreeningId(100L);
        record.setProvider(OpenAiCompatibleProvider.NAME);
        record.setModelName("gpt-4o-mini");
        record.setPromptVersion("v1");
        record.setRequestStatus("SUCCESS");
        record.setResponseText("{\"explanation\":\"E\",\"alternatives\":\"A\",\"seeDoctor\":\"S\",\"emergency\":\"EM\"}");
        record.setCreatedAt(LocalDateTime.now());
        when(adviceMapper.selectOne(any())).thenReturn(record);

        AiAdviceView view = aiAdviceService.latest(2L, 100L);

        assertThat(view.explanation()).isEqualTo("E");
        assertThat(view.alternatives()).isEqualTo("A");
        assertThat(view.seeDoctor()).isEqualTo("S");
        assertThat(view.emergency()).isEqualTo("EM");
        assertThat(view.fallbackUsed()).isFalse();
    }

    @Test
    void latestShouldFallbackWhenStoredTextInvalid() {
        when(screeningService.get(2L, 100L)).thenReturn(screening("阿莫西林胶囊", "MATCHED", "HIGH", 1,
                "检测到高风险关联", List.of(hit("阿莫西林", "青霉素类", "DIRECT"))));
        AiAdviceRecord record = new AiAdviceRecord();
        record.setAdviceId(6L);
        record.setScreeningId(100L);
        record.setProvider(TemplateAdviceProvider.NAME);
        record.setModelName(TemplateAdviceProvider.MODEL);
        record.setPromptVersion("v1");
        record.setRequestStatus("SUCCESS");
        record.setResponseText("not-a-json");
        when(adviceMapper.selectOne(any())).thenReturn(record);

        AiAdviceView view = aiAdviceService.latest(2L, 100L);

        assertThat(view.explanation()).contains("阿莫西林");
        assertThat(view.emergency()).contains("120");
    }

    @Test
    void inputSummaryShouldBeTruncatedToLimit() {
        String longName = "药".repeat(3000);
        AiAdviceInput input = new AiAdviceInput(longName, "MATCHED", "HIGH", 1, "结论", List.of());
        String summary = aiAdviceService.buildInputSummary(input);
        assertThat(summary.length()).isLessThanOrEqualTo(1000);
    }
}
