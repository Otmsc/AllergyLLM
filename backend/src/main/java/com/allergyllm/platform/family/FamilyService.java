package com.allergyllm.platform.family;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.family.dto.AcceptInvitationRequest;
import com.allergyllm.platform.family.dto.FamilyMemberView;
import com.allergyllm.platform.family.dto.InvitationRequest;
import com.allergyllm.platform.family.dto.InvitationView;
import com.allergyllm.platform.mapper.FamilyInvitationMapper;
import com.allergyllm.platform.mapper.ProfileAccessMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.mapper.UserProfileMapper;
import com.allergyllm.platform.profile.ProfileAccess;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.UserProfile;
import com.allergyllm.platform.user.SysUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class FamilyService {

    private static final Set<String> PERMISSIONS = Set.of("VIEW", "EDIT");
    private static final long DEFAULT_EXPIRE_HOURS = 24L * 7; // 7 天
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ProfileService profileService;
    private final ProfileAccessMapper accessMapper;
    private final UserProfileMapper profileMapper;
    private final SysUserMapper userMapper;
    private final FamilyInvitationMapper invitationMapper;
    private final FamilyActivityService activityService;

    public FamilyService(ProfileService profileService, ProfileAccessMapper accessMapper,
                         UserProfileMapper profileMapper, SysUserMapper userMapper,
                         FamilyInvitationMapper invitationMapper,
                         FamilyActivityService activityService) {
        this.profileService = profileService;
        this.accessMapper = accessMapper;
        this.profileMapper = profileMapper;
        this.userMapper = userMapper;
        this.invitationMapper = invitationMapper;
        this.activityService = activityService;
    }

    /**
     * 档案持有人生成邀请码（DEC-076）：不透明随机 token，库内仅存 SHA-256 哈希；
     * 一次性接受、可撤销、可过期。邀请码不再是 JWT，不能用作登录 Bearer。
     */
    public InvitationView createInvitation(Long userId, Long profileId, InvitationRequest request) {
        profileService.requireOwner(userId, profileId);
        String permission = normalizePermission(request.permissionCode());
        long maxSeconds = Duration.ofHours(DEFAULT_EXPIRE_HOURS * 4).toSeconds(); // 最长 28 天
        long expireSeconds;
        if (request.expireMinutes() != null && request.expireMinutes() > 0) {
            expireSeconds = Math.min(Duration.ofMinutes(request.expireMinutes()).toSeconds(), maxSeconds);
        } else {
            long expireHours = request.expireHours() == null || request.expireHours() <= 0
                    ? DEFAULT_EXPIRE_HOURS
                    : Math.min(request.expireHours(), DEFAULT_EXPIRE_HOURS * 4);
            expireSeconds = Duration.ofHours(expireHours).toSeconds();
        }
        UserProfile profile = profileMapper.selectById(profileId);

        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        FamilyInvitation invitation = new FamilyInvitation();
        invitation.setOwnerUserId(userId);
        invitation.setProfileId(profileId);
        invitation.setPermissionCode(permission);
        invitation.setTokenHash(sha256(code));
        invitation.setExpiresAt(LocalDateTime.now().plusSeconds(expireSeconds));
        invitationMapper.insert(invitation);
        activityService.record(profileId, userId, "OWNER", "FAMILY_INVITE", "FAMILY",
                invitation.getInvitationId(),
                "生成家属邀请码（" + permissionLabel(permission) + "，有效期 " + expireText(expireSeconds) + "）");

        return new InvitationView(code, profileId, profile.getProfileName(), permission, expireSeconds);
    }

    /**
     * 被邀请人输入邀请码接受共享（DEC-076）：一次性；已接受/已撤销/过期一律拒绝；
     * 持有人撤销成员后未使用的邀请同步作废，撤销后重放旧码无效。
     */
    @Transactional
    public FamilyMemberView acceptInvitation(Long userId, AcceptInvitationRequest request) {
        FamilyInvitation invitation = invitationMapper.selectOne(Wrappers.<FamilyInvitation>lambdaQuery()
                .eq(FamilyInvitation::getTokenHash, sha256(request.inviteCode().trim())));
        if (invitation == null) {
            throw new BizException(ErrorCode.VALIDATION, "邀请码无效");
        }
        LocalDateTime now = LocalDateTime.now();
        if (invitation.getRevokedAt() != null) {
            throw new BizException(ErrorCode.VALIDATION, "邀请码已失效（共享已被撤销），请联系持有人重新邀请");
        }
        if (invitation.getAcceptedAt() != null) {
            throw new BizException(ErrorCode.VALIDATION, "邀请码已被使用（一次性），请联系持有人重新生成");
        }
        if (invitation.getExpiresAt().isBefore(now)) {
            throw new BizException(ErrorCode.VALIDATION, "邀请码已过期，请联系持有人重新生成");
        }
        Long issuerUserId = invitation.getOwnerUserId();
        Long profileId = invitation.getProfileId();
        String permission = invitation.getPermissionCode();

        // 不能接受自己发出的邀请 / 不能加入自己就是 owner 的档案
        if (issuerUserId.equals(userId)) {
            throw new BizException(ErrorCode.VALIDATION, "不能使用自己生成的邀请码（不能加入自己拥有的档案）");
        }
        UserProfile profile = profileMapper.selectById(profileId);
        if (profile == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "邀请码对应的档案不存在");
        }
        if (!profile.getOwnerUserId().equals(issuerUserId)) {
            throw new BizException(ErrorCode.VALIDATION, "邀请码已失效（持有人已不再是档案所有者）");
        }
        if (profile.getOwnerUserId().equals(userId)) {
            throw new BizException(ErrorCode.VALIDATION, "不能使用自己生成的邀请码（不能加入自己拥有的档案）");
        }

        ProfileAccess existing = accessMapper.selectOne(Wrappers.<ProfileAccess>lambdaQuery()
                .eq(ProfileAccess::getProfileId, profileId)
                .eq(ProfileAccess::getUserId, userId));
        // 同一人对同一档案只允许保留一条有效授权：已是有效成员时不允许凭新邀请码重复加入
        if (existing != null && existing.getAccessStatus() != null && existing.getAccessStatus() == 1
                && (existing.getExpiresAt() == null || existing.getExpiresAt().isAfter(now))) {
            throw new BizException(ErrorCode.VALIDATION, "你已经是该档案的家庭成员，无需重复使用邀请码");
        }

        // 原子消费邀请码：仅当仍未接受、未撤销且未过期时才置位；并发/重复提交只有一个请求能成功
        int claimed = invitationMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<FamilyInvitation>()
                        .eq("invitation_id", invitation.getInvitationId())
                        .isNull("accepted_at")
                        .isNull("revoked_at")
                        .gt("expires_at", now)
                        .set("accepted_at", now)
                        .set("accepted_by_user_id", userId));
        if (claimed == 0) {
            FamilyInvitation latest = invitationMapper.selectById(invitation.getInvitationId());
            if (latest != null && latest.getRevokedAt() != null) {
                throw new BizException(ErrorCode.VALIDATION, "邀请码已失效（共享已被撤销），请联系持有人重新邀请");
            }
            throw new BizException(ErrorCode.VALIDATION, "邀请码已被使用（一次性），请联系持有人重新生成");
        }
        invitation.setAcceptedAt(now);
        invitation.setAcceptedByUserId(userId);

        ProfileAccess access;
        if (existing != null) {
            // 曾被撤销或已过期的成员凭持有人新发出的一次性邀请可重新加入（新授权意图）
            access = existing;
            access.setPermissionCode(permission);
            access.setAccessStatus(1);
            access.setGrantedByUserId(issuerUserId);
            // DEC-082：共享授权继承本次邀请的有效期（到期自动失效）
            access.setExpiresAt(invitation.getExpiresAt());
            accessMapper.updateById(access);
        } else {
            access = new ProfileAccess();
            access.setProfileId(profileId);
            access.setUserId(userId);
            access.setPermissionCode(permission);
            access.setGrantedByUserId(issuerUserId);
            access.setAccessStatus(1);
            access.setExpiresAt(invitation.getExpiresAt());
            accessMapper.insert(access);
        }
        activityService.record(profileId, userId, permission, "FAMILY_ACCEPT", "MEMBER",
                access.getAccessId(), "接受家庭共享邀请（" + permissionLabel(permission) + "，"
                        + (invitation.getExpiresAt() == null ? "长期有效"
                        : "有效期至 " + invitation.getExpiresAt().toLocalDate()) + "）");
        return buildMemberView(access, profile);
    }

    /**
     * 档案持有人查看已绑定成员；或已被授权家属查看自己管理的档案。
     */
    public List<FamilyMemberView> listMembers(Long userId, Long profileId) {
        // 持有人视角：返回所有成员
        String permission = profileService.requireAccess(userId, profileId, false);
        boolean isOwner = "OWNER".equals(permission);

        List<ProfileAccess> accesses;
        if (isOwner) {
            accesses = accessMapper.selectList(Wrappers.<ProfileAccess>lambdaQuery()
                    .eq(ProfileAccess::getProfileId, profileId)
                    .orderByDesc(ProfileAccess::getAccessStatus)
                    .orderByDesc(ProfileAccess::getCreatedAt));
        } else {
            // 非 owner 只能看到自己的授权
            accesses = accessMapper.selectList(Wrappers.<ProfileAccess>lambdaQuery()
                    .eq(ProfileAccess::getProfileId, profileId)
                    .eq(ProfileAccess::getUserId, userId)
                    .orderByDesc(ProfileAccess::getCreatedAt));
        }
        if (accesses.isEmpty()) {
            return new ArrayList<>();
        }

        Set<Long> userIds = accesses.stream()
                .map(ProfileAccess::getUserId)
                .collect(Collectors.toSet());
        accesses.stream().map(ProfileAccess::getGrantedByUserId).forEach(userIds::add);
        List<SysUser> users = userMapper.selectBatchIds(userIds);
        Map<Long, SysUser> userByUserId = users.stream()
                .collect(Collectors.toMap(SysUser::getUserId, u -> u, (a, b) -> a));
        UserProfile profile = profileMapper.selectById(profileId);

        List<FamilyMemberView> result = new ArrayList<>();
        if (isOwner) {
            // 把 owner 自己也塞进列表头，前端展示更直观
            SysUser owner = userByUserId.get(userId);
            result.add(new FamilyMemberView(null, userId,
                    owner == null ? null : owner.getUsername(),
                    owner == null ? null : owner.getPhone(),
                    "OWNER", null, "档案所有者",
                    profile != null ? profile.getCreatedAt() : null,
                    null, null, 1, null, false));
        }
        for (ProfileAccess access : accesses) {
            result.add(buildMemberView(access, profile, userByUserId));
        }
        return result;
    }

    /**
     * 持有人撤销成员 / 家属主动退出共享
     */
    @Transactional
    public void revoke(Long userId, Long accessId) {
        ProfileAccess access = accessMapper.selectById(accessId);
        if (access == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "绑定关系不存在");
        }
        UserProfile profile = profileMapper.selectById(access.getProfileId());
        if (profile == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "档案不存在");
        }
        // 权限：持有人可以撤任意成员；被授权人可以撤自己那条
        boolean canRevoke = profile.getOwnerUserId().equals(userId)
                || access.getUserId().equals(userId);
        if (!canRevoke) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权撤销该绑定");
        }
        accessMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<ProfileAccess>()
                .eq("access_id", accessId)
                .set("access_status", 0));
        // DEC-076：撤销共享同步作废该档案未使用的邀请，防旧码重放重新授权
        invitationMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<FamilyInvitation>()
                .eq("profile_id", access.getProfileId())
                .isNull("accepted_at")
                .isNull("revoked_at")
                .set("revoked_at", LocalDateTime.now()));
        boolean ownerRevoked = profile.getOwnerUserId().equals(userId);
        activityService.record(access.getProfileId(), userId,
                ownerRevoked ? "OWNER" : access.getPermissionCode(),
                "FAMILY_REVOKE", "MEMBER", accessId,
                ownerRevoked ? "撤销家属共享授权" : "主动退出家庭共享");
    }

    /**
     * 持有人为家属成员设置/清除备注（DEC-058）。空串或空白视为清除。
     */
    @Transactional
    public FamilyMemberView updateRemark(Long userId, Long profileId, Long accessId, String remark) {
        profileService.requireOwner(userId, profileId);
        String normalized = remark == null || remark.isBlank() ? null : remark.trim();
        if (normalized != null && normalized.length() > 50) {
            throw new BizException(ErrorCode.VALIDATION, "备注最长 50 个字符");
        }
        ProfileAccess access = accessMapper.selectOne(Wrappers.<ProfileAccess>lambdaQuery()
                .eq(ProfileAccess::getAccessId, accessId)
                .eq(ProfileAccess::getProfileId, profileId));
        if (access == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "绑定关系不存在");
        }
        // 显式 set 列，保证空备注能真正写回 NULL（updateById 会忽略 null 字段）
        accessMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<ProfileAccess>()
                .eq("access_id", accessId)
                .set("member_remark", normalized));
        access.setMemberRemark(normalized);
        activityService.record(profileId, userId, "OWNER", "FAMILY_REMARK", "MEMBER", accessId,
                normalized == null ? "清除家属备注" : "设置家属备注：" + normalized);
        return buildMemberView(access, profileMapper.selectById(profileId));
    }

    /**
     * 持有人升级/降级家属权限 VIEW ↔ EDIT。
     */
    @Transactional
    public FamilyMemberView updatePermission(Long userId, Long profileId, Long accessId,
                                             String permissionCode) {
        profileService.requireOwner(userId, profileId);
        String permission = normalizePermission(permissionCode);
        ProfileAccess access = accessMapper.selectOne(Wrappers.<ProfileAccess>lambdaQuery()
                .eq(ProfileAccess::getAccessId, accessId)
                .eq(ProfileAccess::getProfileId, profileId));
        if (access == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "绑定关系不存在");
        }
        String before = access.getPermissionCode();
        access.setPermissionCode(permission);
        accessMapper.updateById(access);
        activityService.record(profileId, userId, "OWNER", "FAMILY_PERMISSION", "MEMBER", accessId,
                "调整家属共享权限：" + permissionLabel(before) + " → " + permissionLabel(permission));
        return buildMemberView(access, profileMapper.selectById(profileId));
    }

    /**
     * DEC-082：档案所有者设置/清除家属授权有效期。
     * expireHours 为空或 0 表示长期有效；上限 8760 小时（365 天）；到期后 requireAccess 自动拒绝。
     */
    @Transactional
    public FamilyMemberView updateExpiry(Long userId, Long profileId, Long accessId, Long expireHours) {
        profileService.requireOwner(userId, profileId);
        ProfileAccess access = accessMapper.selectOne(Wrappers.<ProfileAccess>lambdaQuery()
                .eq(ProfileAccess::getAccessId, accessId)
                .eq(ProfileAccess::getProfileId, profileId));
        if (access == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "绑定关系不存在");
        }
        LocalDateTime expiresAt = null;
        if (expireHours != null && expireHours > 0) {
            long capped = Math.min(expireHours, 24L * 365);
            expiresAt = LocalDateTime.now().plusSeconds(Duration.ofHours(capped).toSeconds());
        }
        accessMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<ProfileAccess>()
                .eq("access_id", accessId)
                .set("expires_at", expiresAt));
        access.setExpiresAt(expiresAt);
        activityService.record(profileId, userId, "OWNER", "FAMILY_EXPIRY", "MEMBER", accessId,
                expiresAt == null ? "将家属授权设为长期有效"
                        : "将家属授权有效期设为 " + (expireHours > 24 ? (expireHours / 24) + " 天" : expireHours + " 小时"));
        return buildMemberView(access, profileMapper.selectById(profileId));
    }

    // ------------------------------ helpers ----------------------------------

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    private FamilyMemberView buildMemberView(ProfileAccess access, UserProfile profile) {
        return buildMemberView(access, profile, null);
    }

    private FamilyMemberView buildMemberView(ProfileAccess access, UserProfile profile,
                                              Map<Long, SysUser> userByUserId) {
        if (userByUserId == null) {
            userByUserId = userMapper.selectBatchIds(List.of(access.getUserId(),
                    access.getGrantedByUserId() == null ? access.getUserId() : access.getGrantedByUserId()))
                    .stream()
                    .collect(Collectors.toMap(SysUser::getUserId, u -> u, (a, b) -> a));
        }
        SysUser member = userByUserId.get(access.getUserId());
        SysUser granter = access.getGrantedByUserId() == null ? null
                : userByUserId.get(access.getGrantedByUserId());
        return new FamilyMemberView(access.getAccessId(), access.getUserId(),
                member == null ? null : member.getUsername(),
                member == null ? null : member.getPhone(),
                access.getPermissionCode(),
                access.getMemberRemark(),
                relationLabel(profile),
                access.getCreatedAt(), access.getGrantedByUserId(),
                granter == null ? null : granter.getUsername(),
                access.getAccessStatus(), access.getExpiresAt(), FamilyMemberView.isExpired(access));
    }

    private static String permissionLabel(String permission) {
        return "EDIT".equals(permission) ? "可编辑照护者" : "只读亲属";
    }

    private static String relationLabel(UserProfile profile) {
        if (profile == null || profile.getRelationToOwner() == null) return null;
        return profile.getRelationToOwner();
    }

    private String normalizePermission(String permissionCode) {
        String normalized = (permissionCode == null || permissionCode.isBlank()
                ? "VIEW" : permissionCode.trim().toUpperCase(Locale.ROOT));
        if (!PERMISSIONS.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, "permissionCode 只能是 VIEW 或 EDIT");
        }
        return normalized;
    }

    private String expireText(long seconds) {
        if (seconds % 3600 == 0) {
            return (seconds / 3600) + " 小时";
        }
        if (seconds % 60 == 0) {
            return (seconds / 60) + " 分钟";
        }
        return seconds + " 秒";
    }
}
