package com.allergyllm.platform.medication;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.mapper.AdverseReactionMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.MedicationRecordMapper;
import com.allergyllm.platform.medication.dto.MedicationRequest;
import com.allergyllm.platform.medication.dto.MedicationView;
import com.allergyllm.platform.medication.dto.ReactionRequest;
import com.allergyllm.platform.medication.dto.ReactionView;
import com.allergyllm.platform.profile.ProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class MedicationService {

    private static final Set<String> MEDICATION_STATUS = Set.of("CURRENT", "COMPLETED", "STOPPED");
    private static final Set<String> SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH", "UNKNOWN");
    private static final Set<String> REPORT_SOURCES = Set.of("USER", "FAMILY", "OTHER");
    private static final int MAX_PAGE_SIZE = 50;

    private final ProfileService profileService;
    private final MedicationRecordMapper medicationMapper;
    private final AdverseReactionMapper reactionMapper;
    private final DrugMapper drugMapper;
    private final com.allergyllm.platform.consent.ConsentService consentService;
    private final com.allergyllm.platform.family.FamilyActivityService activityService;

    public MedicationService(ProfileService profileService, MedicationRecordMapper medicationMapper,
                             AdverseReactionMapper reactionMapper, DrugMapper drugMapper,
                             com.allergyllm.platform.consent.ConsentService consentService,
                             com.allergyllm.platform.family.FamilyActivityService activityService) {
        this.profileService = profileService;
        this.medicationMapper = medicationMapper;
        this.reactionMapper = reactionMapper;
        this.drugMapper = drugMapper;
        this.consentService = consentService;
        this.activityService = activityService;
    }

    public PageView<MedicationView> listMedications(Long userId, Long profileId, int page, int size) {
        profileService.requireAccess(userId, profileId, false);
        Page<MedicationRecord> query = new Page<>(normalizePage(page), normalizeSize(size));
        IPage<MedicationRecord> result = medicationMapper.selectPage(query,
                Wrappers.<MedicationRecord>lambdaQuery()
                        .eq(MedicationRecord::getProfileId, profileId)
                        .orderByDesc(MedicationRecord::getCreatedAt)
                        .orderByDesc(MedicationRecord::getMedicationId));
        List<MedicationView> items = result.getRecords().stream().map(MedicationView::from).toList();
        return new PageView<>(result.getTotal(), result.getCurrent(), result.getSize(), items);
    }

    @Transactional
    public MedicationView createMedication(Long userId, Long profileId, MedicationRequest request) {
        String role = profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        MedicationRecord record = new MedicationRecord();
        applyMedication(record, request);
        record.setProfileId(profileId);
        record.setCreatedBy(userId);
        LocalDateTime now = LocalDateTime.now();
        record.setCreatedAt(now);
        record.setUpdatedAt(now);
        medicationMapper.insert(record);
        activityService.record(profileId, userId, role, "MEDICATION_CREATE", "MEDICATION",
                record.getMedicationId(), "新增用药记录：" + record.getDrugNameSnapshot());
        return MedicationView.from(record);
    }

    @Transactional
    public MedicationView updateMedication(Long userId, Long profileId, Long medicationId,
                                           MedicationRequest request) {
        String role = profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        MedicationRecord record = requireMedication(profileId, medicationId);
        applyMedication(record, request);
        record.setUpdatedAt(LocalDateTime.now());
        medicationMapper.updateById(record);
        activityService.record(profileId, userId, role, "MEDICATION_UPDATE", "MEDICATION",
                medicationId, "更新用药记录：" + record.getDrugNameSnapshot());
        return MedicationView.from(record);
    }

    @Transactional
    public void deleteMedication(Long userId, Long profileId, Long medicationId) {
        String role = profileService.requireAccess(userId, profileId, true);
        MedicationRecord record = requireMedication(profileId, medicationId);
        // 保留反应日志：先解除关联，再删除用药记录，避免外键约束吞掉历史
        reactionMapper.update(null, new UpdateWrapper<AdverseReaction>()
                .eq("medication_id", medicationId)
                .set("medication_id", null));
        medicationMapper.deleteById(medicationId);
        activityService.record(profileId, userId, role, "MEDICATION_DELETE", "MEDICATION",
                medicationId, "删除用药记录：" + record.getDrugNameSnapshot());
    }

    public PageView<ReactionView> listReactions(Long userId, Long profileId, Long medicationId,
                                                int page, int size) {
        profileService.requireAccess(userId, profileId, false);
        Page<AdverseReaction> query = new Page<>(normalizePage(page), normalizeSize(size));
        IPage<AdverseReaction> result = reactionMapper.selectPage(query,
                Wrappers.<AdverseReaction>lambdaQuery()
                        .eq(AdverseReaction::getProfileId, profileId)
                        .eq(medicationId != null, AdverseReaction::getMedicationId, medicationId)
                        .orderByDesc(AdverseReaction::getOccurredAt)
                        .orderByDesc(AdverseReaction::getReactionId));
        List<ReactionView> items = result.getRecords().stream().map(ReactionView::from).toList();
        return new PageView<>(result.getTotal(), result.getCurrent(), result.getSize(), items);
    }

    @Transactional
    public ReactionView createReaction(Long userId, Long profileId, ReactionRequest request) {
        String role = profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        AdverseReaction reaction = new AdverseReaction();
        applyReaction(profileId, reaction, request);
        reaction.setCreatedAt(LocalDateTime.now());
        reactionMapper.insert(reaction);
        activityService.record(profileId, userId, role, "REACTION_CREATE", "REACTION",
                reaction.getReactionId(), "新增反应日志：" + (reaction.getDrugNameSnapshot() == null
                        ? "未关联药品" : reaction.getDrugNameSnapshot()));
        return ReactionView.from(reaction);
    }

    @Transactional
    public ReactionView updateReaction(Long userId, Long profileId, Long reactionId,
                                       ReactionRequest request) {
        String role = profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        AdverseReaction reaction = requireReaction(profileId, reactionId);
        applyReaction(profileId, reaction, request);
        reactionMapper.updateById(reaction);
        activityService.record(profileId, userId, role, "REACTION_UPDATE", "REACTION",
                reactionId, "更新反应日志：" + (reaction.getDrugNameSnapshot() == null
                        ? "未关联药品" : reaction.getDrugNameSnapshot()));
        return ReactionView.from(reaction);
    }

    @Transactional
    public void deleteReaction(Long userId, Long profileId, Long reactionId) {
        String role = profileService.requireAccess(userId, profileId, true);
        AdverseReaction reaction = requireReaction(profileId, reactionId);
        reactionMapper.deleteById(reactionId);
        activityService.record(profileId, userId, role, "REACTION_DELETE", "REACTION",
                reactionId, "删除反应日志：" + (reaction.getDrugNameSnapshot() == null
                        ? "未关联药品" : reaction.getDrugNameSnapshot()));
    }

    private void applyMedication(MedicationRecord record, MedicationRequest request) {
        String status = requireEnum(request.medicationStatus(), MEDICATION_STATUS, "CURRENT",
                "medicationStatus");
        if (request.startDate() != null && request.endDate() != null
                && request.endDate().isBefore(request.startDate())) {
            throw new BizException(ErrorCode.VALIDATION, "结束用药日期不能早于开始用药日期");
        }
        if (request.drugId() != null && drugMapper.selectById(request.drugId()) == null) {
            throw new BizException(ErrorCode.VALIDATION, "药品不存在");
        }
        record.setDrugId(request.drugId());
        record.setDrugNameSnapshot(request.drugName().trim());
        record.setDoseDesc(trimToNull(request.doseDesc()));
        record.setFrequencyDesc(trimToNull(request.frequencyDesc()));
        record.setStartDate(request.startDate());
        record.setEndDate(request.endDate());
        record.setMedicationStatus(status);
        record.setNote(trimToNull(request.note()));
    }

    private void applyReaction(Long profileId, AdverseReaction reaction, ReactionRequest request) {
        String severity = requireEnum(request.severityCode(), SEVERITIES, "UNKNOWN", "severityCode");
        String source = requireEnum(request.reportSource(), REPORT_SOURCES, "USER", "reportSource");
        String drugName = trimToNull(request.drugName());
        if (request.medicationId() != null) {
            MedicationRecord medication = requireMedication(profileId, request.medicationId());
            if (drugName == null) {
                drugName = medication.getDrugNameSnapshot();
            }
        }
        reaction.setProfileId(profileId);
        reaction.setMedicationId(request.medicationId());
        reaction.setDrugNameSnapshot(drugName);
        reaction.setOccurredAt(request.occurredAt() == null ? LocalDateTime.now() : request.occurredAt());
        reaction.setSymptomDesc(request.symptomDesc().trim());
        reaction.setSeverityCode(severity);
        reaction.setOutcomeDesc(trimToNull(request.outcomeDesc()));
        reaction.setReportSource(source);
        reaction.setNote(trimToNull(request.note()));
    }

    private MedicationRecord requireMedication(Long profileId, Long medicationId) {
        MedicationRecord record = medicationMapper.selectById(medicationId);
        if (record == null || !record.getProfileId().equals(profileId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "用药记录不存在");
        }
        return record;
    }

    private AdverseReaction requireReaction(Long profileId, Long reactionId) {
        AdverseReaction reaction = reactionMapper.selectById(reactionId);
        if (reaction == null || !reaction.getProfileId().equals(profileId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "反应记录不存在");
        }
        return reaction;
    }

    private String requireEnum(String value, Set<String> allowed, String fallback, String field) {
        String normalized = value == null || value.isBlank()
                ? fallback : value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, field + " 取值不合法");
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private long normalizePage(int page) {
        return page < 1 ? 1 : page;
    }

    private long normalizeSize(int size) {
        if (size < 1) {
            return 10;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
