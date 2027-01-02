package com.allergyllm.platform.admin.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 知识治理工作台返回结构（DEC-083 方案 6）。
 * 只读统计与列表；写操作沿用现有规则审核/来源核验接口与审计留痕。
 */
public final class GovernanceViews {

    private GovernanceViews() {
    }

    public record OverviewView(
            RuleStats rules,
            SourceStats sources,
            ImageStats images,
            ImportStats imports,
            List<UncoveredIngredientView> uncoveredIngredients,
            List<SourceLinkBoardView> pendingSourceLinks,
            List<ImageIssueView> imageIssues,
            List<AuditLogView> recentAuditLogs) {
    }

    public record RuleStats(
            long ingredientTotal,
            long ingredientCovered,
            long ingredientUncovered,
            int coverageRate,
            long ruleTotal,
            long ruleApproved,
            long rulePending,
            long ruleRejected) {
    }

    public record SourceStats(
            long sourceTotal,
            long sourceActive,
            long drugSourceVerified,
            long drugSourcePending,
            long drugSourceRejected,
            long ingredientSourceVerified,
            long ingredientSourcePending,
            long ingredientSourceRejected) {
    }

    public record ImageStats(
            long drugTotal,
            long withImage,
            long missingImage,
            long placeholderImage) {
    }

    public record ImportStats(
            long batchTotal,
            long successCount,
            long partialCount,
            long failedCount,
            long runningCount,
            LocalDateTime lastFinishedAt) {
    }

    public record UncoveredIngredientView(
            Long ingredientId,
            String standardName,
            String englishName,
            String ingredientType,
            long drugCount,
            Integer recordStatus) {
    }

    public record SourceLinkBoardView(
            String linkType,
            Long linkId,
            Long entityId,
            String entityName,
            Long sourceId,
            String sourceName,
            String sourceType,
            String sourceItemRef,
            Integer isPrimary,
            String verifiedStatus,
            LocalDateTime verifiedAt) {
    }

    public record ImageIssueView(
            Long drugId,
            String genericName,
            String brandName,
            String imageUrl,
            Integer drugStatus,
            String issueType) {
    }

    public record AuditLogView(
            Long auditId,
            Long operatorUserId,
            String operatorName,
            String entityType,
            Long entityId,
            String operationType,
            String beforeData,
            String afterData,
            String changeReason,
            LocalDateTime createdAt) {
    }
}
