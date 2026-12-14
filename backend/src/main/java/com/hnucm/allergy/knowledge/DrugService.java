package com.hnucm.allergy.knowledge;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.common.PageView;
import com.hnucm.allergy.knowledge.dto.DrugDetailView;
import com.hnucm.allergy.knowledge.dto.DrugSummaryView;
import com.hnucm.allergy.knowledge.dto.IngredientItemView;
import com.hnucm.allergy.knowledge.dto.SourceItemView;
import com.hnucm.allergy.mapper.DrugAliasMapper;
import com.hnucm.allergy.mapper.DrugIngredientMapper;
import com.hnucm.allergy.mapper.DrugMapper;
import com.hnucm.allergy.mapper.DrugSourceMapper;
import com.hnucm.allergy.mapper.IngredientMapper;
import com.hnucm.allergy.mapper.KnowledgeSourceMapper;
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
    private final DrugIngestionService ingestion;

    public DrugService(DrugMapper drugMapper, DrugAliasMapper drugAliasMapper,
                       DrugIngredientMapper drugIngredientMapper, IngredientMapper ingredientMapper,
                       DrugSourceMapper drugSourceMapper, KnowledgeSourceMapper knowledgeSourceMapper,
                       DrugIngestionService ingestion) {
        this.drugMapper = drugMapper;
        this.drugAliasMapper = drugAliasMapper;
        this.drugIngredientMapper = drugIngredientMapper;
        this.ingredientMapper = ingredientMapper;
        this.drugSourceMapper = drugSourceMapper;
        this.knowledgeSourceMapper = knowledgeSourceMapper;
        this.ingestion = ingestion;
    }

    /**
     * 先本地查 → 命中直接返回；
     * 本地未命中 → 调外部 API 拉取 + 回填 → 再本地查；
     * 全部未命中 → 返回空页。
     */
    public PageView<DrugSummaryView> search(String keyword, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "keyword 不能为空");
        }
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        PageView<DrugSummaryView> localOnly = doSearchLocal(kw, pageNo, pageSize);
        if (!localOnly.items().isEmpty()) {
            return localOnly; // 本地优先：命中直接返回，不触发远程
        }

        // 本地未命中 → 尝试外部拉取并回填
        try {
            List<Long> fetched = ingestion.ingest(kw);
            if (!fetched.isEmpty()) {
                log.info("外部回填命中 {} 条 keyword={}", fetched.size(), kw);
                return doSearchLocal(kw, pageNo, pageSize);
            }
        } catch (Exception ex) {
            // 外部拉取异常不能阻断核心搜索
            log.warn("外部药品拉取失败 keyword={}: {}", kw, ex.getMessage());
        }
        return localOnly; // 全部未命中 → 原样返回空
    }

    /** 仅查本地，不走外部（供 registry 列表等使用） */
    public PageView<DrugSummaryView> localSearch(String keyword, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "keyword 不能为空");
        }
        return doSearchLocal(kw, Math.max(page, 1), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }

    /** 常见药品列表 —— 本地 drug_status=1 全部，按 created_at 倒序 */
    public PageView<DrugSummaryView> registry(int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        IPage<Drug> result = drugMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<Drug>lambdaQuery()
                        .eq(Drug::getDrugStatus, 1)
                        .orderByDesc(Drug::getCreatedAt));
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
