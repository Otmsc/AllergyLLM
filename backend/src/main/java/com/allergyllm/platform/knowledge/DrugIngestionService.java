package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.knowledge.external.ExternalDrugFetcher;
import com.allergyllm.platform.knowledge.external.FetchedDrug;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * 外部数据源候选药品 → 本地 MySQL 的归一化写入服务（仅管理端显式导入调用）。
 *
 * 契约变更（DEC-076 外部评审整改）：
 *  - 用户端药品查询（DrugService.search）不再调用本服务，不触发任何外部抓取；
 *  - 只有管理员在管理端对外部候选执行「导入」时才写入；
 *  - 导入的药品默认 drug_status=0（待审），需管理员在药品管理中复核后置为有效才会对用户可见；
 *  - 归一化策略：ingredient.standard_name 精确匹配 → english_name 精确匹配 → 新建成分。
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

    /** 导入结果：drugId、是否新建、处理到的成分条目数。 */
    public record ImportedDrug(Long drugId, boolean created, int ingredientCount) {
    }

    /**
     * 导入一条已经管理员确认的外部候选药品。
     * 默认以 drugStatus=0（待审）落库；若同通用名+同厂商的药品已存在，仅补全空白字段，不覆盖人工维护内容。
     */
    @Transactional
    public ImportedDrug importCandidate(FetchedDrug fd, int drugStatus) {
        if (fd == null || fd.genericName() == null || fd.genericName().isBlank()) {
            throw new IllegalArgumentException("外部候选缺少通用名，无法导入");
        }
        DrugUpsertResult upsert = upsertDrug(fd, drugStatus);
        int ingredientCount = 0;
        if (fd.ingredients() != null && !fd.ingredients().isEmpty()) {
            ingredientCount = upsertIngredients(upsert.drug().getDrugId(), fd.ingredients());
        }
        log.info("外部候选药品导入 drugId={} created={} source={} ingredients={}",
                upsert.drug().getDrugId(), upsert.created(), fetcher.sourceName(), ingredientCount);
        return new ImportedDrug(upsert.drug().getDrugId(), upsert.created(), ingredientCount);
    }

    private record DrugUpsertResult(Drug drug, boolean created) {
    }

    private DrugUpsertResult upsertDrug(FetchedDrug fd, int drugStatus) {
        String gn = fd.genericName().trim();
        String mfr = trimToNull(fd.manufacturer());
        // 不限状态查找同通用名记录，避免重复落库或覆盖已停用药品
        List<Drug> existingList = drugMapper.selectList(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getGenericName, gn));
        Drug existing = null;
        if (!existingList.isEmpty()) {
            existing = existingList.get(0);
            if (mfr != null) {
                Drug matched = existingList.stream()
                        .filter(d -> d.getManufacturer() != null
                                && norm(d.getManufacturer()).equals(norm(mfr)))
                        .findFirst().orElse(null);
                if (matched != null) {
                    existing = matched;
                }
            }
        }

        if (existing != null) {
            boolean changed = false;
            if (isBlank(existing.getBrandName()) && !isBlank(fd.brandName())) {
                existing.setBrandName(fd.brandName());
                changed = true;
            }
            if (isBlank(existing.getManufacturer()) && !isBlank(fd.manufacturer())) {
                existing.setManufacturer(fd.manufacturer());
                changed = true;
            }
            if (isBlank(existing.getDosageForm()) && !isBlank(fd.dosageForm())) {
                existing.setDosageForm(fd.dosageForm());
                changed = true;
            }
            if (isBlank(existing.getApprovalNo()) && !isBlank(fd.approvalNo())) {
                existing.setApprovalNo(fd.approvalNo());
                changed = true;
            }
            if (isBlank(existing.getLabelVersion())) {
                existing.setLabelVersion(labelVersionOf(fd));
                changed = true;
            }
            if (changed) {
                drugMapper.updateById(existing);
            }
            return new DrugUpsertResult(existing, false);
        }

        Drug d = new Drug();
        d.setGenericName(gn);
        d.setBrandName(trimToNull(fd.brandName()));
        d.setManufacturer(mfr);
        d.setApprovalNo(trimToNull(fd.approvalNo()));
        String form = fd.dosageForm() != null && !fd.dosageForm().isBlank() ? fd.dosageForm() : fd.route();
        d.setDosageForm(trimToNull(form));
        d.setRegionCode("US");
        d.setLabelVersion(labelVersionOf(fd));
        d.setDrugStatus(drugStatus);
        drugMapper.insert(d);
        return new DrugUpsertResult(d, true);
    }

    /** label_version 列为 VARCHAR(50)，值为 openFDA:import 或 openFDA:import:<externalId 截断>。 */
    private String labelVersionOf(FetchedDrug fd) {
        String base = fetcher.sourceName() + ":import";
        String extId = trimToNull(fd.externalId());
        if (extId == null) {
            return base;
        }
        String candidate = base + ":" + extId;
        return candidate.length() <= 50 ? candidate : candidate.substring(0, 50);
    }

    private int upsertIngredients(Long drugId, List<FetchedDrug.FetchedIngredient> list) {
        int sortNo = 0;
        int processed = 0;
        for (FetchedDrug.FetchedIngredient fi : list) {
            if (fi == null || isBlank(fi.rawName())) {
                continue;
            }
            sortNo++;
            Long ingredientId = resolveIngredient(fi.rawName(), fi.type());
            if (ingredientId == null) {
                continue;
            }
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
            processed++;
        }
        return processed;
    }

    private Long resolveIngredient(String raw, String hintType) {
        String clean = raw.trim();
        String normLow = norm(clean);

        Ingredient found = ingredientMapper.selectOne(
                Wrappers.<Ingredient>query()
                        .eq("record_status", 1)
                        .apply("LOWER(standard_name) = {0}", normLow));
        if (found == null) {
            found = ingredientMapper.selectOne(
                    Wrappers.<Ingredient>query()
                            .eq("record_status", 1)
                            .apply("LOWER(english_name) = {0}", normLow));
        }
        if (found != null) {
            return found.getIngredientId();
        }

        Ingredient ni = new Ingredient();
        ni.setStandardName(clean);
        ni.setEnglishName(normLow);
        ni.setIngredientType(isExcipient(hintType) ? "EXCIPIENT" : "ACTIVE");
        ni.setDescription("外部源导入 · " + fetcher.sourceName());
        ni.setRecordStatus(1);
        ingredientMapper.insert(ni);
        return ni.getIngredientId();
    }

    private static boolean isExcipient(String type) {
        if (type == null) {
            return false;
        }
        String t = type.toUpperCase(Locale.ROOT);
        return t.contains("INACTIVE") || t.contains("EXCIP") || t.contains("INACTIVE_INGREDIENT");
    }

    private static String norm(String s) {
        return s == null ? null : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
