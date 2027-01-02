package com.allergyllm.platform.knowledge.external;

import java.util.List;

/**
 * 外部拉取的药品 DTO —— 不依赖本地 entity，字段以"拿到什么放什么"为原则。
 * 成分列表和来源 ID 均允许为空（不同外部源覆盖度不同）。
 */
public record FetchedDrug(
        String externalId,          // 外部源唯一 ID（如 openfda 商标号或 dailymed SETID）
        String sourceName,          // 数据源标识
        String genericName,         // 通用名（如 AMOXICILLIN）
        String brandName,           // 商品名（如 Amoxil）
        String manufacturer,        // 生产厂商
        String dosageForm,          // 剂型（如 TABLET, ORAL SUSP）
        String route,               // 给药途径（ORAL / TOPICAL ...）
        String approvalNo,          // 批准文号 / 注册号（如有的话）
        List<FetchedIngredient> ingredients  // 成分列表（可为空）
) {
    public record FetchedIngredient(String rawName, String type, String strength) {}
}
