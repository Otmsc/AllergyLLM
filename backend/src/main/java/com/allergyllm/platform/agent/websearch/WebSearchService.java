package com.allergyllm.platform.agent.websearch;

import com.allergyllm.platform.agent.ToolAuditService;
import com.allergyllm.platform.agent.websearch.WebSearchProvider.WebResult;
import com.allergyllm.platform.agent.websearch.WebSearchProvider.WebSearchException;
import com.allergyllm.platform.security.AuthUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CRAG BAD 分支外部检索服务（v0.10）：
 * 限额 → 确定性查询改写 → 基础源（Bing 网页抓取）→ 失效时进阶源（博查 API）→ 全部失败降级。
 * 一次用户问题计一次配额（搜索链），链内每个源的实际请求分别审计（WEB_SEARCH）。
 * 外部结果只作为 UNVERIFIED 科普证据，永不进入规则引擎、不产生风险结论。
 */
@Service
public class WebSearchService {

    public static final String TOOL_NAME = "WEB_SEARCH";
    public static final String STATUS_SKIPPED = "SKIPPED";

    // 口语填充词（v0.10.2）：代词/时间/程度/语气词先剔除，避免搜索引擎聚焦「俺」等生僻字
    // 而返回字典释义类无关结果（BUG-032 实测取证）。
    private static final Pattern FILLER = Pattern.compile(
            "俺们|俺|我们|你们|他们|她们|咱们|我|你|您|他|她|它"
                    + "|刚刚|刚才|今天|昨天|前天|早上|中午|晚上|现在|最近"
                    + "|感觉|觉得|好像|似乎|有点|有些|一点|一些|特别|非常|突然"
                    + "|请问|想问|问一下|帮我|麻烦|想知道|告诉"
                    + "|吃了点|吃了些|喝了点|喝了些|吃了|喝了|吃过|喝过"
                    + "|是怎么回事|怎么回事|是怎么|为什么|为何|怎么办|哪些|什么"
                    + "|了|的|吗|呢|啊|呀|吧|哦|嘛|啦");
    // 领域主体词表：食物/接触物/吸入物/医学概念，长词在前避免子串抢占
    private static final Pattern SUBJECT = Pattern.compile(
            "口腔过敏综合征|交叉反应|乳糖不耐受|不耐受|组胺|蛋白质|蛋白|漆酚|果酸"
                    + "|荨麻疹|湿疹|皮疹|哮喘|过敏性鼻炎|鼻炎"
                    + "|哈密瓜|火龙果|百香果|牛油果|猕猴桃|奇异果|西红柿|开心果"
                    + "|三文鱼|金枪鱼|小龙虾|大闸蟹|螃蟹|龙虾|生蚝|牡蛎|扇贝|鱿鱼|章鱼|带鱼|鱼"
                    + "|西瓜|芒果|菠萝|凤梨|荔枝|龙眼|桂圆|桃子|桃|苹果|梨|香蕉|草莓|蓝莓|樱桃|葡萄"
                    + "|橙子|柑橘|柚子|柠檬|甜瓜|木瓜|石榴|柿子|李子|杏|杨梅|榴莲|山竹"
                    + "|花生|坚果|腰果|杏仁|核桃|榛子|松子|瓜子|芝麻"
                    + "|鸡蛋|鸭蛋|鹅蛋|牛奶|羊奶|奶酪|芝士|酸奶|奶粉|豆浆|豆腐|大豆|黄豆|豆制品"
                    + "|小麦|面粉|麸质|面包|馒头|面条|荞麦|燕麦|玉米|大米"
                    + "|海鲜|虾|蟹|贝|蛤"
                    + "|蜂蜜|蜂胶|花粉|蚕蛹|昆虫"
                    + "|蘑菇|香菇|木耳|银耳|竹笋|芹菜|香菜|韭菜|菠菜|番茄|茄子|辣椒|大蒜|洋葱|生姜"
                    + "|巧克力|可可|咖啡|啤酒|红酒|白酒|酒"
                    + "|乳胶|橡胶|镍|染发剂|化妆品|香水|香精|防腐剂|添加剂|色素"
                    + "|尘螨|螨虫|霉菌|猫毛|狗毛|皮屑|宠物|蜂蜇|蚊虫|疫苗");
    // 医学领域词：结果必须命中，排除「西瓜视频」等同名品牌与字典释义类污染
    private static final Pattern DOMAIN = Pattern.compile(
            "过敏|症状|不耐受|交叉反应|致敏|皮疹|荨麻疹|哮喘|瘙痒|腹泻|呕吐|休克|呼吸困难");
    // 泛类目词：命中领域词但未提及具体主体时，泛食物过敏科普页仍可保留
    private static final Pattern GENERIC = Pattern.compile("食物|水果|食品|饮食");

    private static final Logger log = LoggerFactory.getLogger(WebSearchService.class);

    private final WebSearchProperties properties;
    private final WebSearchQuotaService quotaService;
    private final ToolAuditService auditService;
    private final BingHtmlSearchProvider bingProvider;
    private final BochaSearchProvider bochaProvider;

    public WebSearchService(WebSearchProperties properties, WebSearchQuotaService quotaService,
                            ToolAuditService auditService, BingHtmlSearchProvider bingProvider,
                            BochaSearchProvider bochaProvider) {
        this.properties = properties;
        this.quotaService = quotaService;
        this.auditService = auditService;
        this.bingProvider = bingProvider;
        this.bochaProvider = bochaProvider;
    }

    /** 检索结果：status=SUCCESS/FAILED/DENIED/SKIPPED；SUCCESS 时 results 非空。 */
    public record Outcome(String status, String providerUsed, List<WebResult> results,
                          String error, long durationMs) {

        public boolean success() {
            return ToolAuditService.SUCCESS.equals(status) && results != null && !results.isEmpty();
        }
    }

    public Outcome search(AuthUser user, Long conversationId, String question) {
        if (!properties.isEnabled()) {
            return new Outcome(STATUS_SKIPPED, null, List.of(), "外部检索未启用", 0);
        }
        long start = System.currentTimeMillis();
        String query = rewrite(question);
        String deny = quotaService.tryAcquire(user.userId());
        if (deny != null) {
            long elapsed = System.currentTimeMillis() - start;
            auditService.record(user.userId(), conversationId, TOOL_NAME,
                    Map.of("query", query), ToolAuditService.DENIED, deny, elapsed);
            return new Outcome(ToolAuditService.DENIED, null, List.of(), deny, elapsed);
        }
        StringBuilder errors = new StringBuilder();
        for (WebSearchProvider provider : List.of(bingProvider, bochaProvider)) {
            if (!provider.available()) {
                continue;
            }
            long attemptStart = System.currentTimeMillis();
            try {
                List<WebResult> results = provider.search(query, properties.getMaxResults());
                // 相关性门禁（v0.10.2）：无关结果全部丢弃视为该源失败，防止字典释义等
                // 垃圾证据污染引用面板；宁可降级纯通用知识回答（BUG-032）。
                List<WebResult> relevant = filterRelevant(results, question);
                if (relevant.isEmpty()) {
                    throw new WebSearchException("检索结果与问题无关（相关性过滤后为空）");
                }
                long elapsed = System.currentTimeMillis() - attemptStart;
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("query", query);
                args.put("provider", provider.name());
                args.put("resultCount", relevant.size());
                auditService.record(user.userId(), conversationId, TOOL_NAME, args,
                        ToolAuditService.SUCCESS, null, elapsed);
                return new Outcome(ToolAuditService.SUCCESS, provider.name(), relevant, null,
                        System.currentTimeMillis() - start);
            } catch (WebSearchException ex) {
                long elapsed = System.currentTimeMillis() - attemptStart;
                log.warn("外部检索源 {} 失败：{}", provider.name(), ex.getMessage());
                auditService.record(user.userId(), conversationId, TOOL_NAME,
                        Map.of("query", query, "provider", provider.name()),
                        ToolAuditService.FAILED, ex.getMessage(), elapsed);
                if (errors.length() > 0) {
                    errors.append("；");
                }
                errors.append(provider.name()).append(": ").append(ex.getMessage());
            }
        }
        return new Outcome(ToolAuditService.FAILED, null, List.of(), errors.toString(),
                System.currentTimeMillis() - start);
    }

    /**
     * 确定性查询改写 v2（零模型调用）：优先抽取领域主体词重组为关键词查询
     * （「俺刚刚吃了点西瓜 感觉身体不舒服」→「西瓜 过敏 症状 原因」）；
     * 抽不出主体词时退回「去标点 + 去口语填充词 + 领域词补齐」。
     */
    String rewrite(String question) {
        Set<String> subjects = extractSubjects(question);
        if (!subjects.isEmpty()) {
            StringBuilder query = new StringBuilder(String.join(" ", subjects));
            if (subjects.stream().noneMatch(s -> s.contains("过敏"))) {
                query.append(" 过敏");
            }
            return query.append(" 症状 原因").toString();
        }
        String cleaned = question.replaceAll("[？?！!。，,、；;：:\\s]+", " ").trim();
        cleaned = FILLER.matcher(cleaned).replaceAll(" ").replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) {
            cleaned = question.replaceAll("[？?！!。，,、；;：:\\s]+", " ").trim();
        }
        if (!cleaned.contains("过敏")) {
            cleaned = cleaned + " 过敏原";
        }
        return cleaned;
    }

    /** 抽取问题中的领域主体词（去重、保序），供改写与相关性过滤共用。 */
    Set<String> extractSubjects(String question) {
        Set<String> subjects = new LinkedHashSet<>();
        Matcher matcher = SUBJECT.matcher(question);
        while (matcher.find()) {
            subjects.add(matcher.group());
        }
        return subjects;
    }

    /**
     * 相关性门禁 v2：标题+摘要必须命中医学领域词；问题含主体词时还须命中
     * 该主体词或泛类目词，防止「西瓜视频」这类仅含主体词的同名品牌页混入证据。
     */
    List<WebResult> filterRelevant(List<WebResult> results, String question) {
        Set<String> subjects = extractSubjects(question);
        return results.stream().filter(result -> {
            String text = (result.title() == null ? "" : result.title()) + " "
                    + (result.snippet() == null ? "" : result.snippet());
            if (!DOMAIN.matcher(text).find()) {
                return false;
            }
            return subjects.isEmpty()
                    || subjects.stream().anyMatch(text::contains)
                    || GENERIC.matcher(text).find();
        }).toList();
    }
}
