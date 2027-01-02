package com.allergyllm.platform.agent.websearch;

import java.util.List;

/**
 * 外部网页搜索源 SPI（CRAG BAD 分支）。
 * 实现只返回标题/URL/摘要，不追抓任意网页正文（控制 SSRF 与注入面）。
 * 失败（超时/空壳页/额度不足/解析失败）一律抛 WebSearchException，由上层降级。
 */
public interface WebSearchProvider {

    String name();

    /** 当前源是否可用（如博查需要 Key）。 */
    boolean available();

    List<WebResult> search(String query, int maxResults);

    /** 外部搜索结果条目：全部按 UNVERIFIED 处理，永不进入规则引擎。 */
    record WebResult(String title, String url, String snippet, String siteName) {
    }

    class WebSearchException extends RuntimeException {
        public WebSearchException(String message) {
            super(message);
        }

        public WebSearchException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
