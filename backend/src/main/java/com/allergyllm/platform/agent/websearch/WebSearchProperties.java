package com.allergyllm.platform.agent.websearch;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * CRAG 外部增强配置（v0.10）：
 * 基础源为 cn.bing 网页抓取（免费、尽力而为），失效时自动切换博查 API（需 Key）。
 * 限额防滥用：单用户每日 / 全局每日 / 单用户最小间隔；失败也计数、不返还。
 * Key 只经环境变量 WEB_SEARCH_API_KEY 注入，不写入仓库。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.rag.web-search")
public class WebSearchProperties {

    /** 总开关；关闭后 BAD 分支行为与 v0.9.0 完全一致（仅通用知识兜底）。 */
    private boolean enabled = true;

    /** 单用户每日外部搜索配额（按发起的搜索链计数，含失败）。v0.10.1 按用户要求 10→50。 */
    private int perUserDailyLimit = 50;

    /** 全局每日外部搜索上限（防多账号薅额度，同时封顶费用与封禁风险）。 */
    private int globalDailyLimit = 200;

    /** 单用户两次外部搜索的最小间隔（毫秒），防突发连打。 */
    private long minIntervalMs = 30_000;

    /** 单个外部源请求超时（毫秒）。 */
    private long timeoutMs = 6_000;

    /** 单次搜索最多采纳的结果条数。 */
    private int maxResults = 5;

    /** 博查 Web Search API Key；为空时不启用付费兜底源。 */
    private String bochaApiKey = "";

    private String bochaBaseUrl = "https://api.bochaai.com/v1/web-search";

    private String bingBaseUrl = "https://cn.bing.com/search";
}
