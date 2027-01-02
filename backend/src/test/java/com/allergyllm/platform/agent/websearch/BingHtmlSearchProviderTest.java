package com.allergyllm.platform.agent.websearch;

import com.allergyllm.platform.agent.websearch.WebSearchProvider.WebResult;
import com.allergyllm.platform.agent.websearch.WebSearchProvider.WebSearchException;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Bing 网页抓取源测试：真实结构快照解析、跳转链接还原、空壳页/非 200 失败降级。
 */
class BingHtmlSearchProviderTest {

    private final WebSearchProperties properties = new WebSearchProperties();

    private static final String FIXTURE = """
            <html><body><ol id="b_results">
            <li class="b_algo"><h2><a href="https://www.example.com/mango" h="ID=1">芒果<b>过敏原</b>科普</a></h2>
            <p>芒果果皮含漆酚类物质 &amp; 可能引发接触性皮炎。</p></li>
            <li class="b_algo"><h2 class="b_title"><a href="https://health.example.org/fruit">常见食物过敏原</a></h2>
            <div class="b_caption"><p>八大类过敏原包括牛奶、鸡蛋、坚果等。</p></div></li>
            </ol></body></html>
            """;

    @SuppressWarnings("unchecked")
    private HttpClient clientReturning(int status, String body) throws Exception {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);
        return client;
    }

    @Test
    void parseExtractsTitleUrlSnippet() {
        List<WebResult> results = new BingHtmlSearchProvider(properties).parse(FIXTURE, 5);

        assertThat(results).hasSize(2);
        assertThat(results.get(0).title()).isEqualTo("芒果过敏原科普");
        assertThat(results.get(0).url()).isEqualTo("https://www.example.com/mango");
        assertThat(results.get(0).snippet()).contains("漆酚类物质 & 可能引发");
        assertThat(results.get(0).siteName()).isEqualTo("www.example.com");
        assertThat(results.get(1).title()).isEqualTo("常见食物过敏原");
    }

    @Test
    void parseCapsAtMaxResults() {
        assertThat(new BingHtmlSearchProvider(properties).parse(FIXTURE, 1)).hasSize(1);
    }

    @Test
    void parseDecodesBingRedirectLink() {
        String real = "https://real.example.com/a";
        String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(real.getBytes(StandardCharsets.UTF_8));
        String html = "<li class=\"b_algo\"><h2><a href=\"https://cn.bing.com/ck/a?u=a1"
                + encoded + "&ntb=1\">标题</a></h2><p>摘要</p></li>";

        List<WebResult> results = new BingHtmlSearchProvider(properties).parse(html, 5);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).url()).isEqualTo(real);
        assertThat(results.get(0).siteName()).isEqualTo("real.example.com");
    }

    @Test
    void emptyShellPageThrowsForFallback() throws Exception {
        BingHtmlSearchProvider provider = new BingHtmlSearchProvider(properties,
                clientReturning(200, "<html><body></body></html>"));

        assertThatThrownBy(() -> provider.search("芒果 过敏原", 5))
                .isInstanceOf(WebSearchException.class)
                .hasMessageContaining("空壳页");
    }

    @Test
    void non200Throws() throws Exception {
        BingHtmlSearchProvider provider = new BingHtmlSearchProvider(properties,
                clientReturning(403, "blocked"));

        assertThatThrownBy(() -> provider.search("芒果 过敏原", 5))
                .isInstanceOf(WebSearchException.class)
                .hasMessageContaining("HTTP 403");
    }
}
