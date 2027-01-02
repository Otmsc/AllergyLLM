package com.allergyllm.platform.knowledge.external;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * openFDA Drug Label API 实现 —— 公开免费，无 key，返回 JSON。
 * 文档：https://open.fda.gov/apis/drug/label/
 *
 * 注意：openFDA 当前版本 label API 不返回 active/inactive_ingredients 字段（已知空缺）。
 * 本实现先把药品基本信息（品牌/通用名/厂商/剂型）取回来，成分字段留空，
 * 后续可换 DailyMed / 其他源或补充规则库。
 */
@Component
public class OpenFdaDrugFetcher implements ExternalDrugFetcher {

    private static final Logger log = LoggerFactory.getLogger(OpenFdaDrugFetcher.class);

    private static final String BASE = "https://api.fda.gov/drug/label.json";

    private final RestTemplate rest;

    public OpenFdaDrugFetcher(@Qualifier("externalRestTemplate") RestTemplate rest) {
        this.rest = rest;
    }

    @Override
    public String sourceName() {
        return "openFDA";
    }

    @Override
    public List<FetchedDrug> search(String keyword) {
        List<FetchedDrug> results = new ArrayList<>();
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return results;
        }
        // openFDA 大小写敏感，转大写 + 去 "胶囊/片" 等中文词提升匹配率
        String normalized = normalizeForOpenFda(kw);
        String url = UriComponentsBuilder.fromHttpUrl(BASE)
                .queryParam("search", "openfda.generic_name:" + normalized
                        + "+OR+openfda.brand_name:" + normalized
                        + "+OR+openfda.generic_name:" + kw.toUpperCase())
                .queryParam("limit", "10")
                .encode(StandardCharsets.UTF_8)
                .toUriString();

        try {
            ResponseEntity<Map> resp = rest.getForEntity(url, Map.class);
            if (resp.getStatusCode().is2xxSuccessful() && resp.getBody() != null) {
                Object rawResults = resp.getBody().get("results");
                if (rawResults instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof Map<?, ?> m) {
                            FetchedDrug d = mapLabel((Map<String, Object>) m);
                            if (d != null) results.add(d);
                        }
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("openFDA 拉取失败 keyword={}: {}", keyword, ex.getMessage());
        }
        return results;
    }

    private FetchedDrug mapLabel(Map<String, Object> label) {
        Map<String, Object> openfda = (Map<String, Object>) label.getOrDefault("openfda", Map.of());
        List<String> brands = strList(openfda.get("brand_name"));
        List<String> generics = strList(openfda.get("generic_name"));
        List<String> mfgs = strList(openfda.get("manufacturer_name"));
        List<String> routes = strList(openfda.get("route"));
        List<String> forms = strList(openfda.get("dosage_form"));

        String generic = firstOr(generics, null);
        if (generic == null) generic = firstOr(brands, null);
        if (generic == null) return null;

        List<FetchedDrug.FetchedIngredient> ingredients = new ArrayList<>();

        return new FetchedDrug(
                firstOr(brands, "") + "|" + firstOr(generics, ""),
                sourceName(),
                generic,
                firstOr(brands, null),
                firstOr(mfgs, null),
                firstOr(forms, null),
                firstOr(routes, null),
                null, // openFDA 当前 label API 不返回批准文号（product_type 是 "HUMAN OTC DRUG" 这种，不是批准文号）
                ingredients
        );
    }

    @SuppressWarnings("unchecked")
    private static List<String> strList(Object raw) {
        if (raw instanceof List<?> list) {
            List<String> out = new ArrayList<>();
            for (Object o : list) if (o != null) out.add(o.toString());
            return out;
        }
        return List.of();
    }

    private static String firstOr(List<String> list, String fallback) {
        for (String s : list) if (s != null && !s.isBlank()) return s;
        return fallback;
    }

    private static String normalizeForOpenFda(String kw) {
        String up = kw.toUpperCase();
        // 中文剂型尾词对 openFDA 无意义，去掉后匹配 generic_name 更准
        String[] noise = {"胶囊", "片", "胶囊剂", "颗粒", "颗粒剂", "口服", "注射液", "注射剂", "软膏", "乳膏", "凝胶", "滴剂", "合剂"};
        for (String n : noise) up = up.replace(n, "");
        return up.trim();
    }
}
