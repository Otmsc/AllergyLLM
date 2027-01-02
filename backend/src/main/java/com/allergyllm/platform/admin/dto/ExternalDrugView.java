package com.allergyllm.platform.admin.dto;

import com.allergyllm.platform.knowledge.external.FetchedDrug;

/**
 * 外部数据源候选药品（只读预览，不落库）。
 */
public record ExternalDrugView(String externalId, String sourceName, String genericName,
                               String brandName, String manufacturer, String dosageForm,
                               String route, String approvalNo, int ingredientCount) {

    public static ExternalDrugView from(FetchedDrug drug) {
        int ingredientCount = drug.ingredients() == null ? 0 : drug.ingredients().size();
        return new ExternalDrugView(drug.externalId(), drug.sourceName(), drug.genericName(),
                drug.brandName(), drug.manufacturer(), drug.dosageForm(), drug.route(),
                drug.approvalNo(), ingredientCount);
    }
}
