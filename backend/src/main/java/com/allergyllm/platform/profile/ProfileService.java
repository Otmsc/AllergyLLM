package com.allergyllm.platform.profile;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.ProfileAccessMapper;
import com.allergyllm.platform.mapper.ProfileAllergyMapper;
import com.allergyllm.platform.mapper.ScreeningDetailMapper;
import com.allergyllm.platform.mapper.UserProfileMapper;
import com.allergyllm.platform.profile.dto.AllergyRequest;
import com.allergyllm.platform.profile.dto.AllergyView;
import com.allergyllm.platform.profile.dto.ProfileRequest;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.screening.ScreeningDetail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProfileService {

    private static final Set<String> RELATIONS =
            Set.of("SELF", "PARENT", "CHILD", "SPOUSE", "OTHER");
    private static final Set<String> SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH", "UNKNOWN");
    private static final Set<String> ALLERGY_STATUS = Set.of("CONFIRMED", "SUSPECTED", "RULED_OUT");
    private static final Set<String> SOURCE_TYPES = Set.of("SELF_REPORTED", "CLINICAL_RECORD", "OTHER");

    private final UserProfileMapper profileMapper;
    private final ProfileAccessMapper accessMapper;
    private final ProfileAllergyMapper allergyMapper;
    private final AllergenMapper allergenMapper;
    private final ScreeningDetailMapper screeningDetailMapper;
    private final com.allergyllm.platform.consent.ConsentService consentService;
    private final com.allergyllm.platform.family.FamilyActivityService activityService;

    public ProfileService(UserProfileMapper profileMapper, ProfileAccessMapper accessMapper,
                          ProfileAllergyMapper allergyMapper, AllergenMapper allergenMapper,
                          ScreeningDetailMapper screeningDetailMapper,
                          com.allergyllm.platform.consent.ConsentService consentService,
                          com.allergyllm.platform.family.FamilyActivityService activityService) {
        this.profileMapper = profileMapper;
        this.accessMapper = accessMapper;
        this.allergyMapper = allergyMapper;
        this.allergenMapper = allergenMapper;
        this.screeningDetailMapper = screeningDetailMapper;
        this.consentService = consentService;
        this.activityService = activityService;
    }

    /** 档案数据主体（所有者）用户 ID，供同意校验使用（DEC-076）。 */
    public Long ownerUserId(Long profileId) {
        UserProfile profile = profileMapper.selectById(profileId);
        return profile == null ? null : profile.getOwnerUserId();
    }

    public List<ProfileView> listAccessible(Long userId) {
        List<ProfileView> result = new ArrayList<>();
        profileMapper.selectList(Wrappers.<UserProfile>lambdaQuery()
                        .eq(UserProfile::getOwnerUserId, userId)
                        .eq(UserProfile::getProfileStatus, 1)
                        .orderByAsc(UserProfile::getProfileId))
                .forEach(p -> result.add(ProfileView.from(p, "OWNER")));

        LocalDateTime now = LocalDateTime.now();
        List<ProfileAccess> shares = accessMapper.selectList(Wrappers.<ProfileAccess>lambdaQuery()
                .eq(ProfileAccess::getUserId, userId)
                .eq(ProfileAccess::getAccessStatus, 1)).stream()
                .filter(a -> a.getExpiresAt() == null || a.getExpiresAt().isAfter(now))
                .toList();
        if (!shares.isEmpty()) {
            Map<Long, String> permissionByProfile = shares.stream()
                    .collect(Collectors.toMap(ProfileAccess::getProfileId,
                            ProfileAccess::getPermissionCode, (a, b) -> a));
            profileMapper.selectBatchIds(permissionByProfile.keySet()).stream()
                    .filter(p -> p.getProfileStatus() != null && p.getProfileStatus() == 1)
                    .sorted((a, b) -> a.getProfileId().compareTo(b.getProfileId()))
                    .forEach(p -> result.add(ProfileView.from(p,
                            permissionByProfile.getOrDefault(p.getProfileId(), "VIEW"))));
        }
        return result;
    }

    @Transactional
    public ProfileView create(Long userId, ProfileRequest request) {
        consentService.requireConsent(userId);
        String relation = requireEnum(request.relationToOwner(), RELATIONS, "relationToOwner");
        int isDefault = request.isDefault() != null && request.isDefault() == 1 ? 1 : 0;
        if (isDefault == 1) {
            clearDefault(userId);
        }
        UserProfile profile = new UserProfile();
        profile.setOwnerUserId(userId);
        profile.setProfileName(request.profileName().trim());
        profile.setRelationToOwner(relation);
        profile.setRemark(request.remark());
        profile.setIsDefault(isDefault);
        profile.setProfileStatus(1);
        profileMapper.insert(profile);
        activityService.record(profile.getProfileId(), userId, "OWNER", "PROFILE_CREATE", "PROFILE",
                profile.getProfileId(), "建立健康档案：「" + profile.getProfileName() + "」");
        return ProfileView.from(profile, "OWNER");
    }

    public ProfileView get(Long userId, Long profileId) {
        String permission = requireAccess(userId, profileId, false);
        return ProfileView.from(profileMapper.selectById(profileId), permission);
    }

    @Transactional
    public ProfileView update(Long userId, Long profileId, ProfileRequest request) {
        requireOwner(userId, profileId);
        String relation = requireEnum(request.relationToOwner(), RELATIONS, "relationToOwner");
        int isDefault = request.isDefault() != null && request.isDefault() == 1 ? 1 : 0;
        if (isDefault == 1) {
            clearDefault(userId);
        }
        UserProfile update = new UserProfile();
        update.setProfileId(profileId);
        update.setProfileName(request.profileName().trim());
        update.setRelationToOwner(relation);
        update.setRemark(request.remark());
        update.setIsDefault(isDefault);
        profileMapper.updateById(update);
        activityService.record(profileId, userId, "OWNER", "PROFILE_UPDATE", "PROFILE", profileId,
                "更新档案信息：「" + update.getProfileName() + "」");
        return ProfileView.from(profileMapper.selectById(profileId), "OWNER");
    }

    @Transactional
    public void disable(Long userId, Long profileId) {
        requireOwner(userId, profileId);
        UserProfile update = new UserProfile();
        update.setProfileId(profileId);
        update.setProfileStatus(0);
        profileMapper.updateById(update);
        activityService.record(profileId, userId, "OWNER", "PROFILE_DISABLE", "PROFILE", profileId,
                "停用档案");
    }

    public List<AllergyView> listAllergies(Long userId, Long profileId) {
        requireAccess(userId, profileId, false);
        List<ProfileAllergy> allergies = allergyMapper.selectList(Wrappers.<ProfileAllergy>lambdaQuery()
                .eq(ProfileAllergy::getProfileId, profileId)
                .orderByDesc(ProfileAllergy::getProfileAllergyId));
        Map<Long, Allergen> allergens = loadAllergens(allergies);
        return allergies.stream().map(a -> {
            Allergen allergen = allergens.get(a.getAllergenId());
            return AllergyView.from(a, allergen == null ? null : allergen.getStandardName());
        }).toList();
    }

    @Transactional
    public AllergyView addAllergy(Long userId, Long profileId, AllergyRequest request) {
        String role = requireAccess(userId, profileId, true);
        consentService.requireConsent(ownerUserId(profileId));
        validateAllergy(request);
        Allergen allergen = allergenMapper.selectById(request.allergenId());
        if (allergen == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "过敏原不存在");
        }
        ProfileAllergy allergy = new ProfileAllergy();
        allergy.setProfileId(profileId);
        allergy.setAllergenId(request.allergenId());
        allergy.setReactionDesc(request.reactionDesc());
        allergy.setSeverityCode(request.severityCode());
        allergy.setRecordStatus(request.recordStatus());
        allergy.setSourceType(request.sourceType());
        allergy.setConfirmedDate(request.confirmedDate());
        allergy.setNote(request.note());
        allergyMapper.insert(allergy);
        activityService.record(profileId, userId, role, "ALLERGY_CREATE", "ALLERGY",
                allergy.getProfileAllergyId(), "新增过敏记录：" + allergen.getStandardName()
                        + "（" + severityLabel(request.severityCode()) + "，"
                        + allergyStatusLabel(request.recordStatus()) + "）");
        return AllergyView.from(allergy, allergen.getStandardName());
    }

    @Transactional
    public AllergyView updateAllergy(Long userId, Long profileId, Long allergyId, AllergyRequest request) {
        String role = requireAccess(userId, profileId, true);
        consentService.requireConsent(ownerUserId(profileId));
        validateAllergy(request);
        ProfileAllergy existing = allergyMapper.selectById(allergyId);
        if (existing == null || !existing.getProfileId().equals(profileId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "过敏记录不存在");
        }
        Allergen allergen = allergenMapper.selectById(request.allergenId());
        if (allergen == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "过敏原不存在");
        }
        ProfileAllergy update = new ProfileAllergy();
        update.setProfileAllergyId(allergyId);
        update.setAllergenId(request.allergenId());
        update.setReactionDesc(request.reactionDesc());
        update.setSeverityCode(request.severityCode());
        update.setRecordStatus(request.recordStatus());
        update.setSourceType(request.sourceType());
        update.setConfirmedDate(request.confirmedDate());
        update.setNote(request.note());
        allergyMapper.updateById(update);
        activityService.record(profileId, userId, role, "ALLERGY_UPDATE", "ALLERGY", allergyId,
                "更新过敏记录：" + allergen.getStandardName() + "（" + severityLabel(request.severityCode())
                        + "，" + allergyStatusLabel(request.recordStatus()) + "）");
        return AllergyView.from(allergyMapper.selectById(allergyId), allergen.getStandardName());
    }

    @Transactional
    public void deleteAllergy(Long userId, Long profileId, Long allergyId) {
        String role = requireAccess(userId, profileId, true);
        ProfileAllergy existing = allergyMapper.selectById(allergyId);
        if (existing == null || !existing.getProfileId().equals(profileId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "过敏记录不存在");
        }
        Allergen allergen = allergenMapper.selectById(existing.getAllergenId());
        // 筛查明细可能外键引用该记录：先置空引用再删除，快照字段保留筛查历史（BUG-058）
        screeningDetailMapper.update(null, Wrappers.<ScreeningDetail>lambdaUpdate()
                .eq(ScreeningDetail::getProfileAllergyId, allergyId)
                .set(ScreeningDetail::getProfileAllergyId, null));
        allergyMapper.deleteById(allergyId);
        activityService.record(profileId, userId, role, "ALLERGY_DELETE", "ALLERGY", allergyId,
                "删除过敏记录：" + (allergen == null ? "#" + allergyId : allergen.getStandardName()));
    }

    public String requireAccess(Long userId, Long profileId, boolean needEdit) {
        UserProfile profile = profileMapper.selectById(profileId);
        if (profile == null || profile.getProfileStatus() == null || profile.getProfileStatus() != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "档案不存在");
        }
        if (profile.getOwnerUserId().equals(userId)) {
            return "OWNER";
        }
        ProfileAccess access = accessMapper.selectOne(Wrappers.<ProfileAccess>lambdaQuery()
                .eq(ProfileAccess::getProfileId, profileId)
                .eq(ProfileAccess::getUserId, userId)
                .eq(ProfileAccess::getAccessStatus, 1));
        if (access == null) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        // DEC-082：共享授权有效期到期自动失效，需持有人重新邀请/续期
        if (access.getExpiresAt() != null && !access.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new BizException(ErrorCode.FORBIDDEN, "共享授权已过期，请联系档案所有者重新授权");
        }
        String permission = access.getPermissionCode();
        if (needEdit && !"EDIT".equals(permission)) {
            throw new BizException(ErrorCode.FORBIDDEN, "该档案为只读共享");
        }
        return permission;
    }

    public void requireOwner(Long userId, Long profileId) {
        UserProfile profile = profileMapper.selectById(profileId);
        if (profile == null || profile.getProfileStatus() == null || profile.getProfileStatus() != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "档案不存在");
        }
        if (!profile.getOwnerUserId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅档案所有者可修改");
        }
    }

    private void clearDefault(Long userId) {
        profileMapper.update(null, Wrappers.<UserProfile>lambdaUpdate()
                .eq(UserProfile::getOwnerUserId, userId)
                .eq(UserProfile::getIsDefault, 1)
                .set(UserProfile::getIsDefault, 0));
    }

    private Map<Long, Allergen> loadAllergens(List<ProfileAllergy> allergies) {
        if (allergies.isEmpty()) {
            return Map.of();
        }
        Set<Long> ids = allergies.stream().map(ProfileAllergy::getAllergenId).collect(Collectors.toSet());
        return allergenMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Allergen::getAllergenId, Function.identity(),
                        (a, b) -> a, LinkedHashMap::new));
    }

    private static String allergyStatusLabel(String status) {
        if (status == null) return "状态未填";
        return switch (status) {
            case "CONFIRMED" -> "已确认";
            case "SUSPECTED" -> "疑似";
            case "RULED_OUT" -> "已排除";
            default -> status;
        };
    }

    private static String severityLabel(String severity) {
        if (severity == null) return "程度未填";
        return switch (severity) {
            case "HIGH" -> "重度";
            case "MEDIUM" -> "中度";
            case "LOW" -> "轻度";
            default -> "程度未填";
        };
    }

    private void validateAllergy(AllergyRequest request) {
        requireEnum(request.severityCode(), SEVERITIES, "severityCode");
        requireEnum(request.recordStatus(), ALLERGY_STATUS, "recordStatus");
        requireEnum(request.sourceType(), SOURCE_TYPES, "sourceType");
    }

    private String requireEnum(String value, Set<String> allowed, String field) {
        if (value == null || !allowed.contains(value)) {
            throw new BizException(ErrorCode.VALIDATION, field + " 取值不合法");
        }
        return value;
    }
}
