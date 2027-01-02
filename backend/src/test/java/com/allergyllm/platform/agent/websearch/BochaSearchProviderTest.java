package com.allergyllm.platform.agent.websearch;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.agent.websearch.WebSearchProvider.WebResult;
import com.allergyllm.platform.agent.websearch.WebSearchProvider.WebSearchException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 博查 API 源测试：Key 缺失不可用、额度不足 403 降级且不回显 Key、成功解析 summary 优先。
 */
class BochaSearchProviderTest {

    private WebSearchProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        properties = new WebSearchProperties();
        properties.setBochaApiKey("sk-unit-test-secret");
    }

    @SuppressWarnings("unchecked")
    private BochaSearchProvider providerReturning(int status, String body) throws Exception {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);
        return new BochaSearchProvider(properties, objectMapper, client);
    }

    @Test
    void availableRequiresKey() {
        BochaSearchProvider provider = new BochaSearchProvider(properties, objectMapper);
        assertThat(provider.available()).isTrue();

        properties.setBochaApiKey("  ");
        assertThat(provider.available()).isFalse();
        assertThatThrownBy(() -> provider.search("芒果 过敏原", 5))
                .isInstanceOf(WebSearchException.class)
                .hasMessageContaining("未配置");
    }

    @Test
    void quota403DegradesWithoutLeakingKey() throws Exception {
        BochaSearchProvider provider = providerReturning(403,
                "{\"message\":\"You do not have enough money or package quota\"}");

        assertThatThrownBy(() -> provider.search("芒果 过敏原", 5))
                .isInstanceOf(WebSearchException.class)
                .hasMessageContaining("HTTP 403")
                .hasMessageContaining("quota")
                .hasMessageNotContaining("sk-unit-test-secret");
    }

    @Test
    void successPrefersSummaryOverSnippet() throws Exception {
        String body = """
                {"code":200,"data":{"webPages":{"value":[
                  {"name":"芒果过敏","url":"https://a.example.com/1",
                   "snippet":"短摘要","summary":"更完整的长摘要","siteName":"a.example.com"},
                  {"name":"无摘要页","url":"https://b.example.com/2","snippet":"仅有短摘要"}
                ]}}}
                """;
        BochaSearchProvider provider = providerReturning(200, body);

        List<WebResult> results = provider.search("芒果 过敏原", 5);

        assertThat(results).hasSize(2);
        assertThat(results.get(0).snippet()).isEqualTo("更完整的长摘要");
        assertThat(results.get(0).siteName()).isEqualTo("a.example.com");
        assertThat(results.get(1).snippet()).isEqualTo("仅有短摘要");
    }

    @Test
    void emptyResultsThrow() throws Exception {
        BochaSearchProvider provider = providerReturning(200,
                "{\"code\":200,\"data\":{\"webPages\":{\"value\":[]}}}");

        assertThatThrownBy(() -> provider.search("芒果 过敏原", 5))
                .isInstanceOf(WebSearchException.class)
                .hasMessageContaining("空结果");
    }

    @Test
    void businessCodeFailureThrows() throws Exception {
        BochaSearchProvider provider = providerReturning(200,
                "{\"code\":500,\"msg\":\"内部错误\"}");

        assertThatThrownBy(() -> provider.search("芒果 过敏原", 5))
                .isInstanceOf(WebSearchException.class)
                .hasMessageContaining("业务失败");
    }
}
