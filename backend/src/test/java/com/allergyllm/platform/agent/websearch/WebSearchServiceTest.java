package com.allergyllm.platform.agent.websearch;

import com.allergyllm.platform.agent.ToolAuditService;
import com.allergyllm.platform.agent.websearch.WebSearchProvider.WebResult;
import com.allergyllm.platform.agent.websearch.WebSearchProvider.WebSearchException;
import com.allergyllm.platform.security.AuthUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 外部检索链测试：Bing 基础源优先 → 失效切博查 → 全部失败降级；限额拒绝与开关短路。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WebSearchServiceTest {

    @Mock
    private WebSearchQuotaService quotaService;
    @Mock
    private ToolAuditService auditService;
    @Mock
    private BingHtmlSearchProvider bingProvider;
    @Mock
    private BochaSearchProvider bochaProvider;

    private WebSearchProperties properties;
    private WebSearchService service;
    private final AuthUser user = new AuthUser(2L, "user", "USER");

    @BeforeEach
    void setUp() {
        properties = new WebSearchProperties();
        service = new WebSearchService(properties, quotaService, auditService,
                bingProvider, bochaProvider);
        when(quotaService.tryAcquire(anyLong())).thenReturn(null);
        when(bingProvider.name()).thenReturn(BingHtmlSearchProvider.NAME);
        when(bingProvider.available()).thenReturn(true);
        when(bochaProvider.name()).thenReturn(BochaSearchProvider.NAME);
        when(bochaProvider.available()).thenReturn(true);
    }

    private List<WebResult> results() {
        return List.of(new WebResult("芒果过敏", "https://example.com/1", "摘要", "example.com"));
    }

    @Test
    void disabledSkipsWithoutQuotaOrAudit() {
        properties.setEnabled(false);

        WebSearchService.Outcome outcome = service.search(user, 1L, "芒果有哪些过敏原");

        assertThat(outcome.status()).isEqualTo(WebSearchService.STATUS_SKIPPED);
        assertThat(outcome.success()).isFalse();
        verify(quotaService, never()).tryAcquire(anyLong());
        verify(auditService, never()).record(any(), any(), anyString(), any(), anyString(),
                any(), anyLong());
    }

    @Test
    void quotaDeniedIsAudited() {
        when(quotaService.tryAcquire(2L)).thenReturn("今日个人外部检索额度已用完");

        WebSearchService.Outcome outcome = service.search(user, 1L, "芒果有哪些过敏原");

        assertThat(outcome.status()).isEqualTo(ToolAuditService.DENIED);
        verify(auditService).record(eq(2L), eq(1L), eq(WebSearchService.TOOL_NAME), any(),
                eq(ToolAuditService.DENIED), eq("今日个人外部检索额度已用完"), anyLong());
        verify(bingProvider, never()).search(anyString(), anyInt());
    }

    @Test
    void bingSuccessShortCircuitsBocha() {
        when(bingProvider.search(anyString(), anyInt())).thenReturn(results());

        WebSearchService.Outcome outcome = service.search(user, 1L, "芒果有哪些过敏原");

        assertThat(outcome.success()).isTrue();
        assertThat(outcome.providerUsed()).isEqualTo(BingHtmlSearchProvider.NAME);
        verify(bochaProvider, never()).search(anyString(), anyInt());
        verify(auditService).record(eq(2L), eq(1L), eq(WebSearchService.TOOL_NAME), any(),
                eq(ToolAuditService.SUCCESS), any(), anyLong());
    }

    @Test
    void bingFailureFallsBackToBocha() {
        when(bingProvider.search(anyString(), anyInt()))
                .thenThrow(new WebSearchException("Bing 返回空壳页或无可解析结果"));
        when(bochaProvider.search(anyString(), anyInt())).thenReturn(results());

        WebSearchService.Outcome outcome = service.search(user, 1L, "芒果有哪些过敏原");

        assertThat(outcome.success()).isTrue();
        assertThat(outcome.providerUsed()).isEqualTo(BochaSearchProvider.NAME);
        verify(auditService).record(eq(2L), eq(1L), eq(WebSearchService.TOOL_NAME), any(),
                eq(ToolAuditService.FAILED), anyString(), anyLong());
        verify(auditService).record(eq(2L), eq(1L), eq(WebSearchService.TOOL_NAME), any(),
                eq(ToolAuditService.SUCCESS), any(), anyLong());
    }

    @Test
    void bothSourcesFailReturnsFailed() {
        when(bingProvider.search(anyString(), anyInt()))
                .thenThrow(new WebSearchException("空壳页"));
        when(bochaProvider.search(anyString(), anyInt()))
                .thenThrow(new WebSearchException("博查返回 HTTP 403"));

        WebSearchService.Outcome outcome = service.search(user, 1L, "芒果有哪些过敏原");

        assertThat(outcome.status()).isEqualTo(ToolAuditService.FAILED);
        assertThat(outcome.error()).contains(BingHtmlSearchProvider.NAME)
                .contains(BochaSearchProvider.NAME);
    }

    @Test
    void unavailableBochaIsSkipped() {
        when(bingProvider.search(anyString(), anyInt()))
                .thenThrow(new WebSearchException("空壳页"));
        when(bochaProvider.available()).thenReturn(false);

        WebSearchService.Outcome outcome = service.search(user, 1L, "芒果有哪些过敏原");

        assertThat(outcome.status()).isEqualTo(ToolAuditService.FAILED);
        verify(bochaProvider, never()).search(anyString(), anyInt());
    }

    @Test
    void rewriteExtractsSubjectTermsFromColloquialQuestion() {
        // BUG-032 复现：整句口语进 Bing 返回「俺」字典释义；改写须抽出主体词重组
        assertThat(service.rewrite("俺刚刚吃了点西瓜 感觉身体不舒服"))
                .isEqualTo("西瓜 过敏 症状 原因");
        assertThat(service.rewrite("芒果有哪些过敏原？")).isEqualTo("芒果 过敏 症状 原因");
        assertThat(service.rewrite("鸡蛋过敏通常和哪些蛋白有关"))
                .isEqualTo("鸡蛋 蛋白 过敏 症状 原因");
    }

    @Test
    void rewriteWithoutSubjectStripsFillersAndAppendsDomainWord() {
        assertThat(service.rewrite("常见过敏原有哪些？")).contains("过敏原");
        assertThat(service.rewrite("俺感觉不太对劲")).isEqualTo("不太对劲 过敏原");
    }

    @Test
    void irrelevantResultsAreFilteredAndFailOverToNextProvider() {
        List<WebResult> dictionary = List.of(new WebResult(
                "俺（汉语文字）_百度百科", "https://baike.baidu.com/item/俺",
                "俺，汉语一级字，读作俺（ǎn），其本义为方言，我。", "baike.baidu.com"));
        when(bingProvider.search(anyString(), anyInt())).thenReturn(dictionary);
        when(bochaProvider.search(anyString(), anyInt())).thenReturn(List.of(new WebResult(
                "西瓜过敏的症状与处理", "https://example.com/watermelon",
                "少数人对西瓜蛋白过敏，可能出现口腔发痒等症状。", "example.com")));

        WebSearchService.Outcome outcome =
                service.search(user, 1L, "俺刚刚吃了点西瓜 感觉身体不舒服");

        assertThat(outcome.success()).isTrue();
        assertThat(outcome.providerUsed()).isEqualTo(BochaSearchProvider.NAME);
        assertThat(outcome.results()).hasSize(1);
        verify(auditService).record(eq(2L), eq(1L), eq(WebSearchService.TOOL_NAME), any(),
                eq(ToolAuditService.FAILED), eq("检索结果与问题无关（相关性过滤后为空）"), anyLong());
    }

    @Test
    void mixedResultsKeepOnlyRelevantOnes() {
        List<WebResult> mixed = List.of(
                new WebResult("俺的释义是什么", "https://wenku.baidu.com/x",
                        "俺的释义是什么？读音、用法与方言分布全解析。", "wenku.baidu.com"),
                new WebResult("芒果过敏", "https://example.com/1", "芒果过敏症状摘要", "example.com"));
        when(bingProvider.search(anyString(), anyInt())).thenReturn(mixed);

        WebSearchService.Outcome outcome = service.search(user, 1L, "芒果有哪些过敏原");

        assertThat(outcome.success()).isTrue();
        assertThat(outcome.results()).hasSize(1);
        assertThat(outcome.results().get(0).title()).isEqualTo("芒果过敏");
    }

    @Test
    void allIrrelevantResultsDegradeToFailed() {
        List<WebResult> dictionary = List.of(new WebResult(
                "俺（汉语文字）_百度百科", "https://baike.baidu.com/item/俺",
                "俺，汉语一级字，本义为方言，我。", "baike.baidu.com"));
        when(bingProvider.search(anyString(), anyInt())).thenReturn(dictionary);
        when(bochaProvider.search(anyString(), anyInt())).thenReturn(dictionary);

        WebSearchService.Outcome outcome =
                service.search(user, 1L, "俺刚刚吃了点西瓜 感觉身体不舒服");

        assertThat(outcome.status()).isEqualTo(ToolAuditService.FAILED);
        assertThat(outcome.error()).contains("无关");
    }

    @Test
    void brandPagesSharingSubjectWordAreFilteredOut() {
        // v0.10.2 实测：Bing 对「西瓜 过敏 症状 原因」返回 4 条「西瓜视频」品牌页，
        // 仅命中主体词不足以判定相关，必须同时命中医学领域词。
        List<WebResult> brand = List.of(
                new WebResult("西瓜视频 - 优质短视频内容平台", "https://www.xiguavideo.com.cn/",
                        "西瓜视频是国内领先的短视频平台，汇聚海量优质视频内容。", "xiguavideo.com.cn"),
                new WebResult("西瓜（葫芦科西瓜属的一种植物）_百度百科", "https://baike.baidu.com/item/西瓜",
                        "西瓜是葫芦科、西瓜属一年生蔓生草本植物，俗称寒瓜。", "baike.baidu.com"));
        when(bingProvider.search(anyString(), anyInt())).thenReturn(brand);
        when(bochaProvider.search(anyString(), anyInt())).thenReturn(brand);

        WebSearchService.Outcome outcome =
                service.search(user, 1L, "俺刚刚吃了点西瓜 感觉身体不舒服");

        assertThat(outcome.status()).isEqualTo(ToolAuditService.FAILED);
        assertThat(outcome.error()).contains("无关");
    }

    @Test
    void genericFoodAllergyPageIsKeptWhenSubjectMissing() {
        List<WebResult> mixed = List.of(
                new WebResult("西瓜视频 - 热门短视频", "https://www.xiguavideo.com.cn/",
                        "热门短视频与优质内容每日精彩不断。", "xiguavideo.com.cn"),
                new WebResult("食物过敏的症状与急救", "https://example.com/food-allergy",
                        "食物过敏可出现皮疹、呕吐甚至呼吸困难，严重时需立即就医。", "example.com"));
        when(bingProvider.search(anyString(), anyInt())).thenReturn(mixed);

        WebSearchService.Outcome outcome =
                service.search(user, 1L, "俺刚刚吃了点西瓜 感觉身体不舒服");

        assertThat(outcome.success()).isTrue();
        assertThat(outcome.results()).hasSize(1);
        assertThat(outcome.results().get(0).title()).isEqualTo("食物过敏的症状与急救");
    }
}
