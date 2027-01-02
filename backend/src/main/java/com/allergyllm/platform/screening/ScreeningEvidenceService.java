package com.allergyllm.platform.screening;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.kg.IngredientSource;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientSourceMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.ScreeningDetailMapper;
import com.allergyllm.platform.mapper.ScreeningRecordMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.screening.dto.ScreeningEvidenceView;
import com.allergyllm.platform.user.SysUser;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ScreeningEvidenceService {

    private static final String DISCLAIMER =
            "本结果由已审核规则引擎判定，仅作用药风险提示，不构成诊断或处方；用药前请以说明书与医师/药师意见为准。";

    private final ScreeningRecordMapper recordMapper;
    private final ScreeningDetailMapper detailMapper;
    private final IngredientAllergenMapper ruleMapper;
    private final KnowledgeSourceMapper sourceMapper;
    private final IngredientSourceMapper ingredientSourceMapper;
    private final SysUserMapper userMapper;
    private final ProfileService profileService;

    public ScreeningEvidenceService(ScreeningRecordMapper recordMapper,
                                    ScreeningDetailMapper detailMapper,
                                    IngredientAllergenMapper ruleMapper,
                                    KnowledgeSourceMapper sourceMapper,
                                    IngredientSourceMapper ingredientSourceMapper,
                                    SysUserMapper userMapper,
                                    ProfileService profileService) {
        this.recordMapper = recordMapper;
        this.detailMapper = detailMapper;
        this.ruleMapper = ruleMapper;
        this.sourceMapper = sourceMapper;
        this.ingredientSourceMapper = ingredientSourceMapper;
        this.userMapper = userMapper;
        this.profileService = profileService;
    }

    public ScreeningEvidenceView get(Long userId, Long screeningId) {
        ScreeningRecord record = recordMapper.selectById(screeningId);
        if (record == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "筛查记录不存在");
        }
        ProfileView profile = profileService.get(userId, record.getProfileId());
        List<ScreeningDetail> details = detailMapper.selectList(
                Wrappers.<ScreeningDetail>lambdaQuery()
                        .eq(ScreeningDetail::getScreeningId, screeningId)
                        .orderByAsc(ScreeningDetail::getDetailId));
        List<Long> relationIds = details.stream().map(ScreeningDetail::getRelationId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, IngredientAllergen> ruleById = relationIds.isEmpty() ? Map.of()
                : ruleMapper.selectBatchIds(relationIds).stream()
                .collect(Collectors.toMap(IngredientAllergen::getRelationId, Function.identity()));
        List<Long> sourceIds = ruleById.values().stream().map(IngredientAllergen::getSourceId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, KnowledgeSource> sourceById = sourceIds.isEmpty() ? Map.of()
                : sourceMapper.selectBatchIds(sourceIds).stream()
                .collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity()));
        Map<Long, String> reviewerName = ruleById.values().stream().map(IngredientAllergen::getReviewedBy)
                .filter(Objects::nonNull).distinct().collect(Collectors.toMap(Function.identity(),
                        id -> {
                            SysUser u = userMapper.selectById(id);
                            return u == null ? "管理员#" + id : u.getUsername();
                        }, (a, b) -> a));

        List<ScreeningEvidenceView.Gap> gaps = new ArrayList<>();
        List<ScreeningEvidenceView.DetailItem> items = new ArrayList<>();
        for (ScreeningDetail detail : details) {
            IngredientAllergen rule = detail.getRelationId() == null ? null : ruleById.get(detail.getRelationId());
            Long sourceId = rule == null ? detail.getSourceId() : rule.getSourceId();
            KnowledgeSource source = sourceId == null ? null : sourceById.get(sourceId);
            boolean verified = sourceId != null && detail.getIngredientId() != null
                    && ingredientSourceMapper.selectCount(Wrappers.<IngredientSource>lambdaQuery()
                    .eq(IngredientSource::getIngredientId, detail.getIngredientId())
                    .eq(IngredientSource::getSourceId, sourceId)
                    .eq(IngredientSource::getVerifiedStatus, "VERIFIED")) > 0;
            String quote = detail.getEvidenceQuoteSnapshot();
            String locator = detail.getEvidenceLocatorSnapshot();
            String level = detail.getEvidenceLevelSnapshot();
            // 历史记录快照无证据字段时回退到当前规则（明确标记为非当时快照由前端提示）
            if (rule != null) {
                if (quote == null) quote = rule.getEvidenceQuote();
                if (locator == null) locator = rule.getEvidenceLocator();
                if (level == null) level = rule.getEvidenceLevel();
            }
            boolean formal = rule != null && "APPROVED".equals(rule.getReviewStatus()) && verified;
            items.add(new ScreeningEvidenceView.DetailItem(detail.getDetailId(), detail.getRelationId(),
                    detail.getIngredientNameSnapshot(), detail.getIngredientRoleSnapshot(),
                    detail.getAllergenNameSnapshot(), detail.getAllergyRecordSnapshot(),
                    detail.getMatchType(), rule == null ? null : rule.getRiskLevel(),
                    detail.getMatchBasisSnapshot(), detail.getReason(), level, quote, locator,
                    source == null ? detail.getSourceTitleSnapshot() : source.getSourceName(),
                    source == null ? null : source.getSourceType(),
                    source == null ? null : source.getPublisher(),
                    source == null ? null : source.getDocumentTitle(),
                    source == null ? null : source.getDocumentNo(),
                    source == null ? null : source.getSourceUrl(),
                    source == null ? null : source.getRevisionDate(),
                    source == null ? (sourceId == null ? "UNRECORDED" : "UNRECORDED") : (verified ? "VERIFIED" : "UNVERIFIED"),
                    rule == null ? null : rule.getReviewStatus(),
                    rule == null ? null : rule.getReviewedAt(),
                    rule == null || rule.getReviewedBy() == null ? null : reviewerName.get(rule.getReviewedBy()),
                    formal));
            if (source == null) {
                gaps.add(new ScreeningEvidenceView.Gap("SOURCE_MISSING", "HIGH", "该规则未记录来源文档信息"));
            } else if (!verified) {
                gaps.add(new ScreeningEvidenceView.Gap("SOURCE_UNVERIFIED", "HIGH", "来源「" + source.getSourceName() + "」尚未在该成分核验为 VERIFIED"));
            }
            if (quote == null || quote.isBlank()) {
                gaps.add(new ScreeningEvidenceView.Gap("EVIDENCE_QUOTE_MISSING", "MEDIUM", "规则来源已登记，但原文摘录待补录"));
            }
            if (locator == null || locator.isBlank()) {
                gaps.add(new ScreeningEvidenceView.Gap("EVIDENCE_LOCATOR_MISSING", "LOW", "缺少原文定位（章节/页码/URL）"));
            }
            if (level == null || level.isBlank()) {
                gaps.add(new ScreeningEvidenceView.Gap("EVIDENCE_LEVEL_MISSING", "LOW", "未标注证据等级（A/B/C/D）"));
            }
        }
        if (!"MATCHED".equals(record.getMatchStatus())) {
            gaps.add(new ScreeningEvidenceView.Gap("NOT_MATCHED", "HIGH",
                    "本次未命中已审核规则或未完成比对；未命中不代表确认安全"));
        }
        String operator = null;
        if (record.getOperatorUserId() != null) {
            SysUser u = userMapper.selectById(record.getOperatorUserId());
            operator = u == null ? null : u.getUsername();
        }
        return new ScreeningEvidenceView(record.getScreeningId(), record.getProfileId(),
                profile.profileName(), record.getDrugNameSnapshot(), record.getManufacturerSnapshot(),
                record.getStrengthSnapshot(), record.getInputDrugName(), record.getMatchStatus(),
                record.getRiskLevel(), record.getResultSummary(), record.getMatchedCount(),
                record.getCreatedAt(), operator, "RULE_ENGINE",
                DISCLAIMER, items, dedupeGaps(gaps));
    }

    private List<ScreeningEvidenceView.Gap> dedupeGaps(List<ScreeningEvidenceView.Gap> gaps) {
        List<ScreeningEvidenceView.Gap> out = new ArrayList<>();
        for (ScreeningEvidenceView.Gap g : gaps) {
            if (out.stream().noneMatch(x -> x.code().equals(g.code()) && x.message().equals(g.message()))) {
                out.add(g);
            }
        }
        return out;
    }
}
