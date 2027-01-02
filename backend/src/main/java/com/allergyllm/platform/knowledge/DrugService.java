package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.knowledge.dto.DrugDetailView;
import com.allergyllm.platform.knowledge.dto.DrugSummaryView;
import com.allergyllm.platform.knowledge.dto.IngredientItemView;
import com.allergyllm.platform.knowledge.dto.SourceItemView;
import com.allergyllm.platform.mapper.DrugAliasMapper;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.DrugSourceMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DrugService {

    private static final Logger log = LoggerFactory.getLogger(DrugService.class);
    private static final int MAX_PAGE_SIZE = 50;

    private final DrugMapper drugMapper;
    private final DrugAliasMapper drugAliasMapper;
    private final DrugIngredientMapper drugIngredientMapper;
    private final IngredientMapper ingredientMapper;
    private final DrugSourceMapper drugSourceMapper;
    private final KnowledgeSourceMapper knowledgeSourceMapper;

    public DrugService(DrugMapper drugMapper, DrugAliasMapper drugAliasMapper,
                       DrugIngredientMapper drugIngredientMapper, IngredientMapper ingredientMapper,
                       DrugSourceMapper drugSourceMapper, KnowledgeSourceMapper knowledgeSourceMapper) {
        this.drugMapper = drugMapper;
        this.drugAliasMapper = drugAliasMapper;
        this.drugIngredientMapper = drugIngredientMapper;
        this.ingredientMapper = ingredientMapper;
        this.drugSourceMapper = drugSourceMapper;
        this.knowledgeSourceMapper = knowledgeSourceMapper;
    }

    /**
     * 仅查询本地已入库的药品（drug_status=1）。
     * 未命中直接返回空页，不触发外部抓取、不写库（DEC-076 / 竞品边界：不做未经审核的自动抓取）。
     * 外部数据须由管理员在管理端显式预览并导入（AdminKnowledgeService.previewExternalDrugs / importExternalDrug）。
     */
    public PageView<DrugSummaryView> search(String keyword, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "keyword 不能为空");
        }
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return doSearchLocal(kw, pageNo, pageSize);
    }

    /** 仅查本地，不走外部（供 registry 列表等使用） */
    public PageView<DrugSummaryView> localSearch(String keyword, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "keyword 不能为空");
        }
        return doSearchLocal(kw, Math.max(page, 1), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }

    /**
     * 常见药品列表 —— 仅展示带药品图片的本地有效药品（无图片/占位图的药品不展示），
     * 中文/本地药品优先展示，其余按录入时间倒序。
     */
    public PageView<DrugSummaryView> registry(int page, int size) {
        return queryRegistry(null, page, size);
    }

    /** 常见药品列表内关键词筛选：沿用 registry 的图片过滤与中文优先排序。 */
    public PageView<DrugSummaryView> registrySearch(String keyword, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "keyword 不能为空");
        }
        return queryRegistry(kw, page, size);
    }

    private PageView<DrugSummaryView> queryRegistry(String kw, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        QueryWrapper<Drug> wrapper = new QueryWrapper<>();
        wrapper.eq("drug_status", 1)
                .isNotNull("image_url")
                .apply("TRIM(image_url) <> ''")
                .apply("image_url NOT LIKE '%placeholder%'");
        if (kw != null) {
            List<Long> aliasDrugIds = drugAliasMapper.selectList(Wrappers.<DrugAlias>lambdaQuery()
                            .like(DrugAlias::getAliasName, kw))
                    .stream().map(DrugAlias::getDrugId).distinct().toList();
            wrapper.and(w -> {
                w.like("generic_name", kw).or().like("brand_name", kw);
                if (!aliasDrugIds.isEmpty()) {
                    w.or().in("drug_id", aliasDrugIds);
                }
            });
        }
        // 中文/本地药品（region_code=CN 或非 openFDA 导入）优先，其余按录入时间倒序
        wrapper.orderByAsc("CASE WHEN region_code = 'CN' OR label_version IS NULL OR label_version NOT LIKE 'openFDA%' THEN 0 ELSE 1 END")
                .orderByDesc("created_at")
                .orderByAsc("drug_id");
        IPage<Drug> result = drugMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        return new PageView<>(result.getTotal(), pageNo, pageSize,
                result.getRecords().stream().map(DrugSummaryView::from).toList());
    }

    private PageView<DrugSummaryView> doSearchLocal(String kw, int pageNo, int pageSize) {
        List<Long> aliasDrugIds = drugAliasMapper.selectList(Wrappers.<DrugAlias>lambdaQuery()
                        .like(DrugAlias::getAliasName, kw))
                .stream().map(DrugAlias::getDrugId).distinct().toList();

        IPage<Drug> result = drugMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<Drug>lambdaQuery()
                        .eq(Drug::getDrugStatus, 1)
                        .and(w -> {
                            w.like(Drug::getGenericName, kw).or().like(Drug::getBrandName, kw);
                            if (!aliasDrugIds.isEmpty()) {
                                w.or().in(Drug::getDrugId, aliasDrugIds);
                            }
                        })
                        .orderByAsc(Drug::getDrugId));
        return new PageView<>(result.getTotal(), pageNo, pageSize,
                result.getRecords().stream().map(DrugSummaryView::from).toList());
    }

    public DrugDetailView detail(Long drugId) {
        Drug drug = drugMapper.selectById(drugId);
        if (drug == null || drug.getDrugStatus() == null || drug.getDrugStatus() != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "药品不存在");
        }
        return new DrugDetailView(drug.getDrugId(), drug.getGenericName(), drug.getBrandName(),
                drug.getFullName(), drug.getEnglishName(), drug.getManufacturer(), drug.getApprovalNo(),
                drug.getDosageForm(), drug.getStrength(), drug.getImageUrl(), drug.getUsageDosage(),
                drug.getIndications(), drug.getContraindications(), drug.getAdverseReactions(),
                drug.getStorage(), drug.getRegionCode(), drug.getLabelVersion(),
                loadIngredients(drugId), loadSources(drugId));
    }

    public List<Drug> loadActiveDrugs(Set<Long> drugIds) {
        if (drugIds.isEmpty()) {
            return List.of();
        }
        return drugMapper.selectBatchIds(drugIds).stream()
                .filter(d -> d.getDrugStatus() != null && d.getDrugStatus() == 1)
                .toList();
    }

    private List<IngredientItemView> loadIngredients(Long drugId) {
        List<DrugIngredient> links = drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getDrugId, drugId)
                .orderByAsc(DrugIngredient::getSortNo));
        if (links.isEmpty()) {
            return List.of();
        }
        Map<Long, Ingredient> ingredientById = ingredientMapper
                .selectBatchIds(links.stream().map(DrugIngredient::getIngredientId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Ingredient::getIngredientId, Function.identity()));
        return links.stream()
                .map(link -> {
                    Ingredient ingredient = ingredientById.get(link.getIngredientId());
                    return new IngredientItemView(link.getIngredientId(),
                            ingredient == null ? null : ingredient.getStandardName(),
                            ingredient == null ? null : ingredient.getEnglishName(),
                            ingredient == null ? null : ingredient.getIngredientType(),
                            link.getIngredientRole(), link.getContentDesc());
                })
                .toList();
    }

    private List<SourceItemView> loadSources(Long drugId) {
        List<DrugSource> links = drugSourceMapper.selectList(Wrappers.<DrugSource>lambdaQuery()
                .eq(DrugSource::getDrugId, drugId));
        if (links.isEmpty()) {
            return List.of();
        }
        Map<Long, KnowledgeSource> sourceById = knowledgeSourceMapper
                .selectBatchIds(links.stream().map(DrugSource::getSourceId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity()));
        return links.stream()
                .filter(link -> sourceById.containsKey(link.getSourceId()))
                .sorted(Comparator.comparing((DrugSource link) -> link.getIsPrimary() == null ? 0 : -link.getIsPrimary())
                        .thenComparing(DrugSource::getDrugSourceId))
                .map(link -> {
                    KnowledgeSource source = sourceById.get(link.getSourceId());
                    return new SourceItemView(source.getSourceId(), source.getSourceName(), source.getSourceType(),
                            source.getPublisher(), source.getDocumentTitle(), source.getDocumentNo(),
                            source.getRevisionDate(), link.getIsPrimary(), link.getVerifiedStatus());
                })
                .toList();
    }
}
