package com.allergyllm.platform.knowledge.external;

import java.util.List;

/**
 * 外部药品数据源统一抽象 —— 实现可以是 openFDA、DailyMed、药智网等。
 * 契约：返回一个"候选药品列表"，调用方（DrugIngestionService）负责把它们归一化并回填本地库。
 */
public interface ExternalDrugFetcher {

    /** 数据源标识，用于日志和追踪 */
    String sourceName();

    /** 查询关键词，返回候选药品；查询不到或外部服务不可用时返回空列表（不抛异常） */
    List<FetchedDrug> search(String keyword);
}
