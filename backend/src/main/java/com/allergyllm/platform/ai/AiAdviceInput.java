package com.allergyllm.platform.ai;

import java.util.List;

/**
 * 发送给模型的最小必要输入：只包含药品与规则结果，不含姓名、手机号、档案名等身份信息。
 */
public record AiAdviceInput(
        String drugName,
        String matchStatus,
        String riskLevel,
        int matchedCount,
        String resultSummary,
        List<Hit> hits) {

    public record Hit(String ingredientName, String allergenName, String matchType, String riskLevel) {
    }
}
