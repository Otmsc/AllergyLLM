package com.allergyllm.platform.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.admin.dto.GovernanceViews;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.kg.IngredientSource;
import com.allergyllm.platform.kg.KnowledgeImportBatch;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.DrugIngredient;
import com.allergyllm.platform.knowledge.DrugSource;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.DrugSourceMapper;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.IngredientSourceMapper;
import com.allergyllm.platform.mapper.KnowledgeAuditLogMapper;
import com.allergyllm.platform.mapper.KnowledgeImportBatchMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 管理端知识治理只读聚合（DEC-083 方案 6）：
 * 规则覆盖率、来源核验看板、药品图片完整性、导入批次概况、审计日志检索与导出。
 */
@Service
public class AdminGovernanceService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int AUDIT_EXPORT_LIMIT = 5000;
    private static final Set<String> VERIFIED_STATUSES = Set.of("VERIFIED", "PENDING", "REJECTED");

    private final IngredientMapper ingredientMapper;
    private final IngredientAllergenMapper ingredientAllergenMapper;
    private final DrugIngredientMapper drugIngredientMapper;
    private final KnowledgeSourceMapper sourceMapper;
    private final DrugSourceMapper drugSourceMapper;
    private final IngredientSourceMapper ingredientSourceMapper;
    private final DrugMapper drugMapper;
    private final KnowledgeImportBatchMapper batchMapper;
    private final KnowledgeAuditLogMapper auditLogMapper;
    private final SysUserMapper userMapper;

    public AdminGovernanceService(IngredientMapper ingredientMapper,
                                  IngredientAllergenMapper ingredientAllergenMapper,
                                  DrugIngredientMapper drugIngredientMapper,
                                  KnowledgeSourceMapper sourceMapper,
                                  DrugSourceMapper drugSourceMapper,
                                  IngredientSourceMapper ingredientSourceMapper,
                                  DrugMapper drugMapper,
                                  KnowledgeImportBatchMapper batchMapper,
                                  KnowledgeAuditLogMapper auditLogMapper,
                                  SysUserMapper userMapper) {
        this.ingredientMapper = ingredientMapper;
        this.ingredientAllergenMapper = ingredientAllergenMapper;
        this.drugIngredientMapper = drugIngredientMapper;
        this.sourceMapper = sourceMapper;
        this.drugSourceMapper = drugSourceMapper;
        this.ingredientSourceMapper = ingredientSourceMapper;
        this.drugMapper = drugMapper;
        this.batchMapper = batchMapper;
        this.auditLogMapper = auditLogMapper;
        this.userMapper = userMapper;
    }

    public GovernanceViews.OverviewView overview() {
        return new GovernanceViews.OverviewView(ruleStats(), sourceStats(), imageStats(), importStats(),
                uncoveredIngredients(),
                listSourceLinks(null, "PENDING", 1, 8).items(),
                listImageIssues("ALL", 1, 8).items(),
                listAuditLogs(null, null, null, null, null, null, null, 1, 8).items());
    }

    // ------------------------------ 规则覆盖率 --------------------------------

    private GovernanceViews.RuleStats ruleStats() {
        List<Ingredient> ingredients = ingredientMapper.selectList(Wrappers.<Ingredient>lambdaQuery()
                .eq(Ingredient::getRecordStatus, 1));
        List<IngredientAllergen> approved = ingredientAllergenMapper.selectList(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .eq(IngredientAllergen::getReviewStatus, "APPROVED"));
        Set<Long> covered = new LinkedHashSet<>();
        for (IngredientAllergen rule : approved) {
            if (rule.getIngredientId() != null) {
                covered.add(rule.getIngredientId());
            }
        }
        long total = ingredients.size();
        long coveredCount = ingredients.stream().filter(i -> covered.contains(i.getIngredientId())).count();
        long uncovered = Math.max(0, total - coveredCount);
        int rate = total == 0 ? 0 : (int) Math.round(coveredCount * 100.0 / total);
        long ruleTotal = ingredientAllergenMapper.selectCount(null);
        long ruleApproved = ingredientAllergenMapper.selectCount(Wrappers.<IngredientAllergen>lambdaQuery()
                .eq(IngredientAllergen::getReviewStatus, "APPROVED"));
        long rulePending = ingredientAllergenMapper.selectCount(Wrappers.<IngredientAllergen>lambdaQuery()
                .eq(IngredientAllergen::getReviewStatus, "PENDING"));
        long ruleRejected = ingredientAllergenMapper.selectCount(Wrappers.<IngredientAllergen>lambdaQuery()
                .eq(IngredientAllergen::getReviewStatus, "REJECTED"));
        return new GovernanceViews.RuleStats(total, coveredCount, uncovered, rate, ruleTotal,
                ruleApproved, rulePending, ruleRejected);
    }

    public List<GovernanceViews.UncoveredIngredientView> uncoveredIngredients() {
        List<Ingredient> ingredients = ingredientMapper.selectList(Wrappers.<Ingredient>lambdaQuery()
                .eq(Ingredient::getRecordStatus, 1));
        List<IngredientAllergen> approved = ingredientAllergenMapper.selectList(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .eq(IngredientAllergen::getReviewStatus, "APPROVED"));
        Set<Long> covered = new LinkedHashSet<>();
        for (IngredientAllergen rule : approved) {
            if (rule.getIngredientId() != null) {
                covered.add(rule.getIngredientId());
            }
        }
        Map<Long, Long> drugCounts = new HashMap<>();
        for (DrugIngredient link : drugIngredientMapper.selectList(null)) {
            drugCounts.merge(link.getIngredientId(), 1L, Long::sum);
        }
        return ingredients.stream()
                .filter(item -> !covered.contains(item.getIngredientId()))
                .map(item -> new GovernanceViews.UncoveredIngredientView(item.getIngredientId(),
                        item.getStandardName(), item.getEnglishName(), item.getIngredientType(),
                        drugCounts.getOrDefault(item.getIngredientId(), 0L), item.getRecordStatus()))
                .sorted(Comparator.comparingLong(GovernanceViews.UncoveredIngredientView::drugCount).reversed()
                        .thenComparing(GovernanceViews.UncoveredIngredientView::ingredientId))
                .limit(30)
                .toList();
    }

    // ------------------------------ 来源核验看板 ------------------------------

    private GovernanceViews.SourceStats sourceStats() {
        long total = sourceMapper.selectCount(null);
        long active = sourceMapper.selectCount(Wrappers.<KnowledgeSource>lambdaQuery()
                .eq(KnowledgeSource::getSourceStatus, 1));
        List<DrugSource> drugLinks = drugSourceMapper.selectList(null);
        List<IngredientSource> ingredientLinks = ingredientSourceMapper.selectList(null);
        return new GovernanceViews.SourceStats(total, active,
                countVerified(drugLinks.stream().map(DrugSource::getVerifiedStatus).toList(), "VERIFIED"),
                countVerified(drugLinks.stream().map(DrugSource::getVerifiedStatus).toList(), "PENDING"),
                countVerified(drugLinks.stream().map(DrugSource::getVerifiedStatus).toList(), "REJECTED"),
                countVerified(ingredientLinks.stream().map(IngredientSource::getVerifiedStatus).toList(), "VERIFIED"),
                countVerified(ingredientLinks.stream().map(IngredientSource::getVerifiedStatus).toList(), "PENDING"),
                countVerified(ingredientLinks.stream().map(IngredientSource::getVerifiedStatus).toList(), "REJECTED"));
    }

    private long countVerified(List<String> statuses, String target) {
        return statuses.stream().filter(target::equals).count();
    }

    public PageView<GovernanceViews.SourceLinkBoardView> listSourceLinks(String linkType,
                                                                         String verifiedStatus,
                                                                         int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String typeFilter = normalizeFilter(linkType, Set.of("DRUG", "INGREDIENT"), "linkType");
        String statusFilter = normalizeFilter(verifiedStatus, VERIFIED_STATUSES, "verifiedStatus");

        List<DrugSource> drugLinks = typeFilter == null || "DRUG".equals(typeFilter)
                ? drugSourceMapper.selectList(null) : List.of();
        List<IngredientSource> ingredientLinks = typeFilter == null || "INGREDIENT".equals(typeFilter)
                ? ingredientSourceMapper.selectList(null) : List.of();

        Set<Long> drugIds = new LinkedHashSet<>();
        for (DrugSource link : drugLinks) {
            if (link.getDrugId() != null) {
                drugIds.add(link.getDrugId());
            }
        }
        Set<Long> ingredientIds = new LinkedHashSet<>();
        for (IngredientSource link : ingredientLinks) {
            if (link.getIngredientId() != null) {
                ingredientIds.add(link.getIngredientId());
            }
        }
        Map<Long, Drug> drugMap = new HashMap<>();
        if (!drugIds.isEmpty()) {
            for (Drug drug : drugMapper.selectBatchIds(drugIds)) {
                drugMap.put(drug.getDrugId(), drug);
            }
        }
        Map<Long, Ingredient> ingredientMap = new HashMap<>();
        if (!ingredientIds.isEmpty()) {
            for (Ingredient ingredient : ingredientMapper.selectBatchIds(ingredientIds)) {
                ingredientMap.put(ingredient.getIngredientId(), ingredient);
            }
        }
        Set<Long> sourceIds = new LinkedHashSet<>();
        for (DrugSource link : drugLinks) {
            if (link.getSourceId() != null) {
                sourceIds.add(link.getSourceId());
            }
        }
        for (IngredientSource link : ingredientLinks) {
            if (link.getSourceId() != null) {
                sourceIds.add(link.getSourceId());
            }
        }
        Map<Long, KnowledgeSource> sourceMap = new HashMap<>();
        if (!sourceIds.isEmpty()) {
            for (KnowledgeSource source : sourceMapper.selectBatchIds(sourceIds)) {
                sourceMap.put(source.getSourceId(), source);
            }
        }

        List<GovernanceViews.SourceLinkBoardView> all = new ArrayList<>();
        for (DrugSource link : drugLinks) {
            String status = statusOrPending(link.getVerifiedStatus());
            if (statusFilter != null && !statusFilter.equals(status)) {
                continue;
            }
            Drug drug = drugMap.get(link.getDrugId());
            KnowledgeSource source = link.getSourceId() == null ? null : sourceMap.get(link.getSourceId());
            all.add(new GovernanceViews.SourceLinkBoardView("DRUG", link.getDrugSourceId(),
                    link.getDrugId(), drug == null ? null : drug.getGenericName(),
                    link.getSourceId(), source == null ? null : source.getSourceName(),
                    source == null ? null : source.getSourceType(), link.getSourceItemRef(),
                    link.getIsPrimary(), status, link.getVerifiedAt()));
        }
        for (IngredientSource link : ingredientLinks) {
            String status = statusOrPending(link.getVerifiedStatus());
            if (statusFilter != null && !statusFilter.equals(status)) {
                continue;
            }
            Ingredient ingredient = ingredientMap.get(link.getIngredientId());
            KnowledgeSource source = link.getSourceId() == null ? null : sourceMap.get(link.getSourceId());
            all.add(new GovernanceViews.SourceLinkBoardView("INGREDIENT", link.getIngredientSourceId(),
                    link.getIngredientId(), ingredient == null ? null : ingredient.getStandardName(),
                    link.getSourceId(), source == null ? null : source.getSourceName(),
                    source == null ? null : source.getSourceType(), link.getSourceItemRef(),
                    link.getIsPrimary(), status, link.getVerifiedAt()));
        }
        all.sort(Comparator.comparing(GovernanceViews.SourceLinkBoardView::linkType)
                .thenComparing(GovernanceViews.SourceLinkBoardView::linkId,
                        Comparator.nullsLast(Comparator.reverseOrder())));
        int total = all.size();
        int from = Math.min((pageNo - 1) * pageSize, total);
        int to = Math.min(from + pageSize, total);
        return new PageView<>(total, pageNo, pageSize, all.subList(from, to));
    }

    private String normalizeFilter(String value, Set<String> allowed, String field) {
        if (value == null || value.isBlank() || "ALL".equalsIgnoreCase(value.trim())) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, field + " 取值不合法");
        }
        return normalized;
    }

    private static String statusOrPending(String status) {
        return status == null || status.isBlank() ? "PENDING" : status;
    }

    // ------------------------------ 图片完整性 --------------------------------

    private GovernanceViews.ImageStats imageStats() {
        List<Drug> drugs = drugMapper.selectList(null);
        long withImage = 0;
        long missing = 0;
        long placeholder = 0;
        for (Drug drug : drugs) {
            String issue = imageIssue(drug);
            if (issue == null) {
                withImage++;
            } else if ("PLACEHOLDER".equals(issue)) {
                placeholder++;
            } else {
                missing++;
            }
        }
        return new GovernanceViews.ImageStats(drugs.size(), withImage, missing, placeholder);
    }

    public PageView<GovernanceViews.ImageIssueView> listImageIssues(String issueType, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String filter = normalizeFilter(issueType, Set.of("MISSING", "PLACEHOLDER", "ALL"), "issueType");
        if (filter == null) {
            filter = "ALL";
        }
        List<Drug> drugs = drugMapper.selectList(Wrappers.<Drug>lambdaQuery().orderByAsc(Drug::getDrugId));
        String finalFilter = filter;
        List<GovernanceViews.ImageIssueView> issues = new ArrayList<>();
        for (Drug drug : drugs) {
            String issue = imageIssue(drug);
            if (issue == null) {
                continue;
            }
            if (!"ALL".equals(finalFilter) && !finalFilter.equals(issue)) {
                continue;
            }
            issues.add(new GovernanceViews.ImageIssueView(drug.getDrugId(), drug.getGenericName(),
                    drug.getBrandName(), drug.getImageUrl(), drug.getDrugStatus(), issue));
        }
        int total = issues.size();
        int from = Math.min((pageNo - 1) * pageSize, total);
        int to = Math.min(from + pageSize, total);
        return new PageView<>(total, pageNo, pageSize, issues.subList(from, to));
    }

    private static String imageIssue(Drug drug) {
        String url = drug.getImageUrl();
        if (url == null || url.trim().isEmpty()) {
            return "MISSING";
        }
        if (url.toLowerCase(Locale.ROOT).contains("placeholder")) {
            return "PLACEHOLDER";
        }
        return null;
    }

    // ------------------------------ 导入概况 ----------------------------------

    private GovernanceViews.ImportStats importStats() {
        long total = batchMapper.selectCount(null);
        long success = countBatches("SUCCESS");
        long partial = countBatches("PARTIAL");
        long failed = countBatches("FAILED");
        long running = countBatches("RUNNING");
        LocalDateTime lastFinished = null;
        IPage<KnowledgeImportBatch> latest = batchMapper.selectPage(new Page<>(1, 1),
                Wrappers.<KnowledgeImportBatch>lambdaQuery()
                        .isNotNull(KnowledgeImportBatch::getFinishedAt)
                        .orderByDesc(KnowledgeImportBatch::getFinishedAt));
        if (!latest.getRecords().isEmpty()) {
            lastFinished = latest.getRecords().get(0).getFinishedAt();
        }
        return new GovernanceViews.ImportStats(total, success, partial, failed, running, lastFinished);
    }

    private long countBatches(String status) {
        return batchMapper.selectCount(Wrappers.<KnowledgeImportBatch>lambdaQuery()
                .eq(KnowledgeImportBatch::getStatus, status));
    }

    // ------------------------------ 审计日志 ----------------------------------

    public PageView<GovernanceViews.AuditLogView> listAuditLogs(String entityType, Long entityId,
                                                               Long operatorUserId, String operationType,
                                                               String keyword, LocalDate from, LocalDate to,
                                                               int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        LambdaQueryWrapper<KnowledgeAuditLog> wrapper = auditWrapper(entityType, entityId, operatorUserId,
                operationType, keyword, from, to);
        wrapper.orderByDesc(KnowledgeAuditLog::getCreatedAt).orderByDesc(KnowledgeAuditLog::getAuditId);
        IPage<KnowledgeAuditLog> result = auditLogMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        return new PageView<>(result.getTotal(), pageNo, pageSize, mapAudits(result.getRecords()));
    }

    public List<GovernanceViews.AuditLogView> ruleHistory(Long relationId) {
        List<KnowledgeAuditLog> logs = auditLogMapper.selectList(Wrappers.<KnowledgeAuditLog>lambdaQuery()
                .eq(KnowledgeAuditLog::getEntityType, "RULE")
                .eq(KnowledgeAuditLog::getEntityId, relationId)
                .orderByDesc(KnowledgeAuditLog::getCreatedAt)
                .orderByDesc(KnowledgeAuditLog::getAuditId));
        return mapAudits(logs);
    }

    public String auditLogsCsv(String entityType, Long entityId, Long operatorUserId, String operationType,
                               String keyword, LocalDate from, LocalDate to) {
        LambdaQueryWrapper<KnowledgeAuditLog> wrapper = auditWrapper(entityType, entityId, operatorUserId,
                operationType, keyword, from, to);
        wrapper.orderByDesc(KnowledgeAuditLog::getCreatedAt).orderByDesc(KnowledgeAuditLog::getAuditId)
                .last("LIMIT " + AUDIT_EXPORT_LIMIT);
        List<GovernanceViews.AuditLogView> rows = mapAudits(auditLogMapper.selectList(wrapper));
        StringBuilder csv = new StringBuilder();
        csv.append("audit_id,created_at,operator_id,operator_name,entity_type,entity_id,operation_type,change_reason,before_data,after_data\n");
        for (GovernanceViews.AuditLogView row : rows) {
            csv.append(csvCell(row.auditId())).append(',')
                    .append(csvCell(row.createdAt())).append(',')
                    .append(csvCell(row.operatorUserId())).append(',')
                    .append(csvCell(row.operatorName())).append(',')
                    .append(csvCell(row.entityType())).append(',')
                    .append(csvCell(row.entityId())).append(',')
                    .append(csvCell(row.operationType())).append(',')
                    .append(csvCell(row.changeReason())).append(',')
                    .append(csvCell(row.beforeData())).append(',')
                    .append(csvCell(row.afterData())).append('\n');
        }
        return csv.toString();
    }

    private LambdaQueryWrapper<KnowledgeAuditLog> auditWrapper(String entityType, Long entityId,
                                                               Long operatorUserId, String operationType,
                                                               String keyword, LocalDate from, LocalDate to) {
        String entityFilter = trimToNull(entityType);
        String operationFilter = trimToNull(operationType);
        String kw = trimToNull(keyword);
        LambdaQueryWrapper<KnowledgeAuditLog> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(entityFilter != null, KnowledgeAuditLog::getEntityType,
                        entityFilter == null ? null : entityFilter.toUpperCase(Locale.ROOT))
                .eq(entityId != null, KnowledgeAuditLog::getEntityId, entityId)
                .eq(operatorUserId != null, KnowledgeAuditLog::getOperatorUserId, operatorUserId)
                .eq(operationFilter != null, KnowledgeAuditLog::getOperationType,
                        operationFilter == null ? null : operationFilter.toUpperCase(Locale.ROOT))
                .ge(from != null, KnowledgeAuditLog::getCreatedAt, from == null ? null : from.atStartOfDay())
                .le(to != null, KnowledgeAuditLog::getCreatedAt,
                        to == null ? null : to.atTime(23, 59, 59))
                .and(kw != null, w -> w.like(KnowledgeAuditLog::getChangeReason, kw)
                        .or().like(KnowledgeAuditLog::getEntityType, kw)
                        .or().like(KnowledgeAuditLog::getBeforeData, kw)
                        .or().like(KnowledgeAuditLog::getAfterData, kw));
        return wrapper;
    }

    private List<GovernanceViews.AuditLogView> mapAudits(List<KnowledgeAuditLog> logs) {
        if (logs.isEmpty()) {
            return List.of();
        }
        Set<Long> operatorIds = new LinkedHashSet<>();
        for (KnowledgeAuditLog log : logs) {
            if (log.getOperatorUserId() != null) {
                operatorIds.add(log.getOperatorUserId());
            }
        }
        Map<Long, String> names = new LinkedHashMap<>();
        if (!operatorIds.isEmpty()) {
            for (SysUser user : userMapper.selectBatchIds(operatorIds)) {
                names.put(user.getUserId(), user.getUsername());
            }
        }
        List<GovernanceViews.AuditLogView> views = new ArrayList<>();
        for (KnowledgeAuditLog log : logs) {
            views.add(new GovernanceViews.AuditLogView(log.getAuditId(), log.getOperatorUserId(),
                    names.get(log.getOperatorUserId()), log.getEntityType(), log.getEntityId(),
                    log.getOperationType(), log.getBeforeData(), log.getAfterData(),
                    log.getChangeReason(), log.getCreatedAt()));
        }
        return views;
    }

    private static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
