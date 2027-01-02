package com.allergyllm.platform.agent.websearch;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 基础外部源：cn.bing 搜索结果页抓取（免费、尽力而为）。
 * 2026-12-04 生产服务器实测：部分请求返回 200 空壳页（无反爬验证码），
 * 以「可解析结果数=0」确定性识别失败，交由上层切换博查或降级通用知识。
 * 只解析标题/URL/摘要，不追抓结果页正文；解析失败不会输出错误内容。
 */
@Component
public class BingHtmlSearchProvider implements WebSearchProvider {

    public static final String NAME = "BING_HTML";

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final Pattern RESULT_BLOCK = Pattern.compile(
            "<li class=\"b_algo\".*?</li>", Pattern.DOTALL);
    private static final Pattern TITLE_LINK = Pattern.compile(
            "<h2[^>]*>\\s*<a[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", Pattern.DOTALL);
    private static final Pattern SNIPPET = Pattern.compile(
            "<p[^>]*>(.*?)</p>", Pattern.DOTALL);
    private static final Pattern TAG = Pattern.compile("<[^>]+>");

    private final WebSearchProperties properties;
    private final HttpClient httpClient;

    @Autowired
    public BingHtmlSearchProvider(WebSearchProperties properties) {
        this(properties, HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMs()))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build());
    }

    BingHtmlSearchProvider(WebSearchProperties properties, HttpClient httpClient) {
        this.properties = properties;
        this.httpClient = httpClient;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public List<WebResult> search(String query, int maxResults) {
        String url = properties.getBingBaseUrl() + "?q="
                + URLEncoder.encode(query, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(properties.getTimeoutMs()))
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .header("Accept", "text/html,application/xhtml+xml")
                .GET()
                .build();
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new WebSearchException("Bing 抓取被中断", ex);
        } catch (Exception ex) {
            throw new WebSearchException("Bing 抓取失败：" + ex.getMessage(), ex);
        }
        if (response.statusCode() != 200) {
            throw new WebSearchException("Bing 返回 HTTP " + response.statusCode());
        }
        List<WebResult> results = parse(response.body(), maxResults);
        if (results.isEmpty()) {
            throw new WebSearchException("Bing 返回空壳页或无可解析结果");
        }
        return results;
    }

    /** 解析 b_algo 结果块；包级可见以便用真实页面快照做单测。 */
    List<WebResult> parse(String html, int maxResults) {
        List<WebResult> results = new ArrayList<>();
        Matcher blocks = RESULT_BLOCK.matcher(html == null ? "" : html);
        while (blocks.find() && results.size() < maxResults) {
            String block = blocks.group();
            Matcher link = TITLE_LINK.matcher(block);
            if (!link.find()) {
                continue;
            }
            String href = decodeRedirect(decodeEntities(link.group(1)));
            String title = decodeEntities(TAG.matcher(link.group(2)).replaceAll("")).trim();
            if (title.isEmpty() || href == null || href.isBlank()) {
                continue;
            }
            Matcher snippet = SNIPPET.matcher(block);
            String text = snippet.find()
                    ? decodeEntities(TAG.matcher(snippet.group(1)).replaceAll("")).trim() : "";
            results.add(new WebResult(title, href, text, siteName(href)));
        }
        return results;
    }

    /** bing.com/ck/a?...&u=a1<base64url> 跳转链接还原为真实 URL；失败时保留原链接。 */
    private String decodeRedirect(String href) {
        if (href == null || !href.contains("bing.com/ck/a")) {
            return href;
        }
        int index = href.indexOf("u=a1");
        if (index < 0) {
            return href;
        }
        String encoded = href.substring(index + 4);
        int end = encoded.indexOf('&');
        if (end >= 0) {
            encoded = encoded.substring(0, end);
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(encoded);
            String real = new String(decoded, StandardCharsets.UTF_8);
            return real.startsWith("http") ? real : href;
        } catch (IllegalArgumentException ex) {
            return href;
        }
    }

    private String siteName(String href) {
        try {
            String host = URI.create(href).getHost();
            return host == null ? null : host;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String decodeEntities(String text) {
        if (text == null) {
            return "";
        }
        String decoded = text
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'");
        Matcher numeric = Pattern.compile("&#(x?)([0-9a-fA-F]+);").matcher(decoded);
        StringBuilder out = new StringBuilder();
        while (numeric.find()) {
            int code = Integer.parseInt(numeric.group(2), numeric.group(1).isEmpty() ? 10 : 16);
            numeric.appendReplacement(out, Matcher.quoteReplacement(
                    code > 0 && code <= 0x10FFFF ? new String(Character.toChars(code)) : ""));
        }
        numeric.appendTail(out);
        return out.toString();
    }
}
