package com.hnucm.allergy.knowledge;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.hnucm.allergy.knowledge.external.ExternalDrugFetcher;
import com.hnucm.allergy.knowledge.external.FetchedDrug;
import com.hnucm.allergy.mapper.DrugIngredientMapper;
import com.hnucm.allergy.mapper.DrugMapper;
import com.hnucm.allergy.mapper.IngredientMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 外部数据源 → 本地 MySQL 的归一化 + 回填服务。
 *
 * 归一化策略（按优先级递减）：
 *   1. ingredient.standard_name 精确匹配（转小写比较）
 *   2. ingredient.english_name 精确匹配
 *   3. 都没有 → 新建 ingredient
 *
 * 注意：ingredient_alias 表虽在 schema.sql 中存在，但对应的 Entity/Mapper 尚未实现，故暂不依赖。
 */
@Service
public class DrugIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DrugIngestionService.class);

    private final ExternalDrugFetcher fetcher;
    private final DrugMapper drugMapper;
    private final IngredientMapper ingredientMapper;
    private final DrugIngredientMapper drugIngredientMapper;

    public DrugIngestionService(ExternalDrugFetcher fetcher,
                                DrugMapper drugMapper,
                                IngredientMapper ingredientMapper,
                                DrugIngredientMapper drugIngredientMapper) {
        this.fetcher = fetcher;
        this.drugMapper = drugMapper;
        this.ingredientMapper = ingredientMapper;
        this.drugIngredientMapper = drugIngredientMapper;
    }

    @Transactional
    public List<Long> ingest(String keyword) {
        List<FetchedDrug> fetched = fetcher.search(keyword);
        if (fetched.isEmpty()) {
            log.info("外部源 {} 未命中 keyword={}", fetcher.sourceName(), keyword);
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (FetchedDrug fd : fetched) {
            try {
                Long drugId = upsertDrug(fd);
                ids.add(drugId);
                if (fd.ingredients() != null && !fd.ingredients().isEmpty()) {
                    upsertIngredients(drugId, fd.ingredients());
                }
            } catch (Exception ex) {
                log.warn("回填失败 drug={}: {}", fd.genericName(), ex.getMessage());
            }
        }
        log.info("外部回填完成 keyword={} source={} 入库{}条", keyword, fetcher.sourceName(), ids.size());
        return ids;
    }

    private Long upsertDrug(FetchedDrug fd) {
        String gn = fd.genericName();
        String mfr = fd.manufacturer();
        // selectOne 可能返回多条（同一 generic_name + 同一 manufacturer 存在不同 fetch 记录），改用 selectList + findFirst
        List<Drug> existingList = drugMapper.selectList(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getDrugStatus, 1)
                .eq(Drug::getGenericName, gn));
        Drug existing = null;
        if (!existingList.isEmpty()) {
            existing = existingList.get(0);
            // 如果有 manufacturer 信息，优先找厂商完全匹配的那条
            if (mfr != null && !mfr.isBlank()) {
                Drug matched = existingList.stream()
                        .filter(d -> d.getManufacturer() != null
                                && norm(d.getManufacturer()).equals(norm(mfr)))
                        .findFirst().orElse(null);
                if (matched != null) existing = matched;
            }
        }

        if (existing != null) {
            boolean changed = false;
            if (isBlank(existing.getBrandName()) && !isBlank(fd.brandName())) { existing.setBrandName(fd.brandName()); changed = true; }
            if (isBlank(existing.getManufacturer()) && !isBlank(fd.manufacturer())) { existing.setManufacturer(fd.manufacturer()); changed = true; }
            if (isBlank(existing.getDosageForm()) && !isBlank(fd.dosageForm())) { existing.setDosageForm(fd.dosageForm()); changed = true; }
            if (isBlank(existing.getApprovalNo()) && !isBlank(fd.approvalNo())) { existing.setApprovalNo(fd.approvalNo()); changed = true; }
            if (isBlank(existing.getLabelVersion())) { existing.setLabelVersion(fetcher.sourceName() + ":fetch"); changed = true; }
            if (changed) drugMapper.updateById(existing);
            return existing.getDrugId();
        }

        Drug d = new Drug();
        d.setGenericName(fd.genericName());
        d.setBrandName(fd.brandName());
        d.setManufacturer(fd.manufacturer());
        d.setApprovalNo(fd.approvalNo());
        String form = fd.dosageForm() != null ? fd.dosageForm() : fd.route();
        d.setDosageForm(form);
        d.setRegionCode("US");
        d.setLabelVersion(fetcher.sourceName() + ":fetch");
        d.setDrugStatus(1);
        drugMapper.insert(d);
        return d.getDrugId();
    }

    private void upsertIngredients(Long drugId, List<FetchedDrug.FetchedIngredient> list) {
        int sortNo = 0;
        for (FetchedDrug.FetchedIngredient fi : list) {
            sortNo++;
            Long ingredientId = resolveIngredient(fi.rawName(), fi.type());
            if (ingredientId == null) continue;
            DrugIngredient link = drugIngredientMapper.selectOne(Wrappers.<DrugIngredient>lambdaQuery()
                    .eq(DrugIngredient::getDrugId, drugId)
                    .eq(DrugIngredient::getIngredientId, ingredientId));
            if (link == null) {
                link = new DrugIngredient();
                link.setDrugId(drugId);
                link.setIngredientId(ingredientId);
                link.setIngredientRole(isExcipient(fi.type()) ? "EXCIPIENT" : "ACTIVE");
                link.setContentDesc(fi.strength());
                link.setSortNo(sortNo);
                drugIngredientMapper.insert(link);
            } else if (link.getSortNo() == null || link.getSortNo() == 0) {
                link.setSortNo(sortNo);
                drugIngredientMapper.updateById(link);
            }
        }
    }

    private Long resolveIngredient(String raw, String hintType) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.trim();
        String normLow = norm(clean);

        // 1) standard_name 精确匹配（用 apply 绕过 Wrappers.lambdaQuery 不支持原生 SQL 的限制）
        Ingredient found = ingredientMapper.selectOne(
                Wrappers.<Ingredient>query()
                        .eq("record_status", 1)
                        .apply("LOWER(standard_name) = {0}", normLow));
        if (found == null) {
            // 2) english_name 精确匹配
            found = ingredientMapper.selectOne(
                    Wrappers.<Ingredient>query()
                            .eq("record_status", 1)
                            .apply("LOWER(english_name) = {0}", normLow));
        }
        if (found != null) return found.getIngredientId();

        // 3) 新建
        Ingredient ni = new Ingredient();
        ni.setStandardName(clean);
        ni.setEnglishName(normLow);
        ni.setIngredientType(isExcipient(hintType) ? "EXCIPIENT" : "ACTIVE");
        ni.setDescription("外部源自动创建 · " + fetcher.sourceName());
        ni.setRecordStatus(1);
        ingredientMapper.insert(ni);
        return ni.getIngredientId();
    }

    private static boolean isExcipient(String type) {
        if (type == null) return false;
        String t = type.toUpperCase(Locale.ROOT);
        return t.contains("INACTIVE") || t.contains("EXCIP") || t.contains("INACTIVE_INGREDIENT");
    }

    private static String norm(String s) {
        if (s == null) return null;
        return s.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
