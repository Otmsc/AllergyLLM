package com.allergyllm.platform.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.admin.dto.AdminMedicationView;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.mapper.AdverseReactionMapper;
import com.allergyllm.platform.mapper.MedicationRecordMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.mapper.UserProfileMapper;
import com.allergyllm.platform.medication.AdverseReaction;
import com.allergyllm.platform.medication.MedicationRecord;
import com.allergyllm.platform.profile.UserProfile;
import com.allergyllm.platform.user.SysUser;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理端用药记录：跨档案分页查询，支持用药时间、药品名称与反应严重程度筛选。
 */
@Service
public class AdminMedicationService {

    private static final Set<String> SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH", "UNKNOWN");
    private static final Map<String, Integer> SEVERITY_RANK = Map.of(
            "UNKNOWN", 0, "LOW", 1, "MEDIUM", 2, "HIGH", 3);
    private static final int MAX_PAGE_SIZE = 50;

    private final MedicationRecordMapper medicationMapper;
    private final AdverseReactionMapper reactionMapper;
    private final UserProfileMapper profileMapper;
    private final SysUserMapper userMapper;

    public AdminMedicationService(MedicationRecordMapper medicationMapper,
                                  AdverseReactionMapper reactionMapper,
                                  UserProfileMapper profileMapper,
                                  SysUserMapper userMapper) {
        this.medicationMapper = medicationMapper;
        this.reactionMapper = reactionMapper;
        this.profileMapper = profileMapper;
        this.userMapper = userMapper;
    }

    public PageView<AdminMedicationView> list(LocalDate fromDate, LocalDate toDate, String drugName,
                                              String reactionType, int page, int size) {
        return list(fromDate, toDate, drugName, reactionType, null, page, size);
    }

    /**
     * 管理端用药记录分页；userId 非空时仅返回该用户名下档案（本人及其创建的家属档案）的用药记录。
     */
    public PageView<AdminMedicationView> list(LocalDate fromDate, LocalDate toDate, String drugName,
                                              String reactionType, Long userId, int page, int size) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BizException(ErrorCode.VALIDATION, "开始日期不能晚于结束日期");
        }
        String severity = normalizeSeverity(reactionType);
        String keyword = drugName == null ? "" : drugName.trim();
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        LambdaQueryWrapper<MedicationRecord> wrapper = Wrappers.<MedicationRecord>lambdaQuery()
                .ge(fromDate != null, MedicationRecord::getStartDate, fromDate)
                .le(toDate != null, MedicationRecord::getStartDate, toDate)
                .like(!keyword.isEmpty(), MedicationRecord::getDrugNameSnapshot, keyword)
                .apply(severity != null,
                        "EXISTS (SELECT 1 FROM adverse_reaction ar "
                                + "WHERE ar.medication_id = medication_record.medication_id "
                                + "AND ar.severity_code = {0})", severity);
        if (userId != null) {
            List<Long> profileIds = profileMapper.selectList(Wrappers.<UserProfile>lambdaQuery()
                            .eq(UserProfile::getOwnerUserId, userId))
                    .stream()
                    .map(UserProfile::getProfileId)
                    .filter(id -> id != null)
                    .toList();
            if (profileIds.isEmpty()) {
                return new PageView<>(0, pageNo, pageSize, List.of());
            }
            wrapper.in(MedicationRecord::getProfileId, profileIds);
        }
        wrapper.orderByDesc(MedicationRecord::getStartDate)
                .orderByDesc(MedicationRecord::getMedicationId);

        IPage<MedicationRecord> result = medicationMapper.selectPage(
                new Page<>(pageNo, pageSize), wrapper);
        List<MedicationRecord> records = result.getRecords();
        if (records.isEmpty()) {
            return new PageView<>(result.getTotal(), pageNo, pageSize, List.of());
        }

        Map<Long, List<AdverseReaction>> reactionsByMedication = loadReactions(records);
        Map<Long, UserProfile> profiles = loadProfiles(records);
        Map<Long, String> usernames = loadOwnerUsernames(profiles);

        List<AdminMedicationView> items = new ArrayList<>(records.size());
        for (MedicationRecord record : records) {
            UserProfile profile = profiles.get(record.getProfileId());
            String ownerUsername = profile == null ? null : usernames.get(profile.getOwnerUserId());
            List<AdverseReaction> reactions = reactionsByMedication.getOrDefault(
                    record.getMedicationId(), List.of());
            ReactionSummary summary = summarize(reactions);
            items.add(new AdminMedicationView(record.getMedicationId(), record.getProfileId(),
                    profile == null ? null : profile.getProfileName(), ownerUsername,
                    record.getDrugId(), record.getDrugNameSnapshot(), record.getDoseDesc(),
                    record.getFrequencyDesc(), record.getStartDate(), record.getEndDate(),
                    record.getMedicationStatus(), record.getNote(), record.getCreatedAt(),
                    reactions.size(), summary.highestSeverity(), summary.latestReactionAt(),
                    summary.latestSymptom()));
        }
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    private Map<Long, List<AdverseReaction>> loadReactions(List<MedicationRecord> records) {
        List<Long> medicationIds = records.stream()
                .map(MedicationRecord::getMedicationId)
                .toList();
        List<AdverseReaction> reactions = reactionMapper.selectList(
                Wrappers.<AdverseReaction>lambdaQuery()
                        .in(AdverseReaction::getMedicationId, medicationIds));
        return reactions.stream()
                .filter(reaction -> reaction.getMedicationId() != null)
                .collect(Collectors.groupingBy(AdverseReaction::getMedicationId));
    }

    private Map<Long, UserProfile> loadProfiles(List<MedicationRecord> records) {
        Set<Long> profileIds = records.stream()
                .map(MedicationRecord::getProfileId)
                .filter(id -> id != null)
                .collect(Collectors.toCollection(HashSet::new));
        if (profileIds.isEmpty()) {
            return Map.of();
        }
        return profileMapper.selectBatchIds(profileIds).stream()
                .collect(Collectors.toMap(UserProfile::getProfileId, profile -> profile,
                        (first, second) -> first));
    }

    private Map<Long, String> loadOwnerUsernames(Map<Long, UserProfile> profiles) {
        Set<Long> ownerIds = profiles.values().stream()
                .map(UserProfile::getOwnerUserId)
                .filter(id -> id != null)
                .collect(Collectors.toCollection(HashSet::new));
        if (ownerIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> usernames = new HashMap<>();
        for (SysUser user : userMapper.selectBatchIds(ownerIds)) {
            usernames.put(user.getUserId(), user.getUsername());
        }
        return usernames;
    }

    private ReactionSummary summarize(List<AdverseReaction> reactions) {
        String highestSeverity = null;
        int highestRank = -1;
        AdverseReaction latest = null;
        for (AdverseReaction reaction : reactions) {
            String code = reaction.getSeverityCode();
            if (code != null) {
                int rank = SEVERITY_RANK.getOrDefault(code, 0);
                if (rank > highestRank) {
                    highestRank = rank;
                    highestSeverity = code;
                }
            }
            if (isLater(reaction, latest)) {
                latest = reaction;
            }
        }
        return new ReactionSummary(highestSeverity,
                latest == null ? null : latest.getOccurredAt(),
                latest == null ? null : latest.getSymptomDesc());
    }

    private boolean isLater(AdverseReaction candidate, AdverseReaction current) {
        if (current == null) {
            return true;
        }
        LocalDateTime candidateTime = candidate.getOccurredAt();
        LocalDateTime currentTime = current.getOccurredAt();
        if (candidateTime != null && currentTime != null) {
            return candidateTime.isAfter(currentTime);
        }
        if (candidateTime != null) {
            return true;
        }
        if (currentTime != null) {
            return false;
        }
        return candidate.getReactionId() != null && current.getReactionId() != null
                && candidate.getReactionId() > current.getReactionId();
    }

    private String normalizeSeverity(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!SEVERITIES.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, "reactionType 取值不合法");
        }
        return normalized;
    }

    private record ReactionSummary(String highestSeverity, LocalDateTime latestReactionAt,
                                   String latestSymptom) {
    }
}
