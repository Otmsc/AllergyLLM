package com.hnucm.allergy.family;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.family.dto.AcceptInvitationRequest;
import com.hnucm.allergy.family.dto.FamilyMemberView;
import com.hnucm.allergy.family.dto.InvitationRequest;
import com.hnucm.allergy.family.dto.InvitationView;
import com.hnucm.allergy.mapper.ProfileAccessMapper;
import com.hnucm.allergy.mapper.SysUserMapper;
import com.hnucm.allergy.mapper.UserProfileMapper;
import com.hnucm.allergy.profile.ProfileAccess;
import com.hnucm.allergy.profile.ProfileService;
import com.hnucm.allergy.profile.UserProfile;
import com.hnucm.allergy.security.JwtUtil;
import com.hnucm.allergy.user.SysUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class FamilyService {

    private static final Set<String> PERMISSIONS = Set.of("VIEW", "EDIT");
    private static final long DEFAULT_EXPIRE_HOURS = 24L * 7; // 7 天

    private final ProfileService profileService;
    private final ProfileAccessMapper accessMapper;
    private final UserProfileMapper profileMapper;
    private final SysUserMapper userMapper;
    private final JwtUtil jwtUtil;

    public FamilyService(ProfileService profileService, ProfileAccessMapper accessMapper,
                         UserProfileMapper profileMapper, SysUserMapper userMapper, JwtUtil jwtUtil) {
        this.profileService = profileService;
        this.accessMapper = accessMapper;
        this.profileMapper = profileMapper;
        this.userMapper = userMapper;
        this.jwtUtil = jwtUtil;
    }

    /**
     * 档案持有人生成邀请码。邀请码本身无状态，过期依赖 JWT exp claim。
     */
    public InvitationView createInvitation(Long userId, Long profileId, InvitationRequest request) {
        profileService.requireOwner(userId, profileId);
        String permission = normalizePermission(request.permissionCode());
        long expireHours = request.expireHours() == null || request.expireHours() <= 0
                ? DEFAULT_EXPIRE_HOURS
                : Math.min(request.expireHours(), DEFAULT_EXPIRE_HOURS * 4); // 最长 28 天
        UserProfile profile = profileMapper.selectById(profileId);

        Instant now = Instant.now();
        String code = Jwts.builder()
                .setSubject(String.valueOf(userId))
                .claim("profileId", profileId)
                .claim("permission", permission)
                .setIssuedAt(java.util.Date.from(now))
                .setExpiration(java.util.Date.from(now.plusSeconds(Duration.ofHours(expireHours).toSeconds())))
                .signWith(jwtUtil.key(), io.jsonwebtoken.SignatureAlgorithm.HS256)
                .compact();

        return new InvitationView(code, profileId, profile.getProfileName(), permission,
                Duration.ofHours(expireHours).toSeconds());
    }

    /**
     * 被邀请人输入邀请码，接受后写入 profile_access。重复接受幂等（已存在则重新激活）。
     */
    @Transactional
    public FamilyMemberView acceptInvitation(Long userId, AcceptInvitationRequest request) {
        InvitationPayload payload = parseInvitation(request.inviteCode());
        Long issuerUserId = payload.issuerUserId();
        Long profileId = payload.profileId();
        String permission = payload.permissionCode();

        // 不能接受自己发出的邀请 / 不能加入自己就是 owner 的档案
        if (issuerUserId.equals(userId)) {
            throw new BizException(ErrorCode.VALIDATION, "不能加入自己拥有的档案");
        }
        UserProfile profile = profileMapper.selectById(profileId);
        if (profile == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "邀请码对应的档案不存在");
        }
        if (!profile.getOwnerUserId().equals(issuerUserId)) {
            throw new BizException(ErrorCode.VALIDATION, "邀请码已失效（持有人已不再是档案所有者）");
        }

        // 幂等：已存在就重新激活并更新权限
        ProfileAccess existing = accessMapper.selectOne(Wrappers.<ProfileAccess>lambdaQuery()
                .eq(ProfileAccess::getProfileId, profileId)
                .eq(ProfileAccess::getUserId, userId));

        ProfileAccess access;
        if (existing != null) {
            access = existing;
            access.setPermissionCode(permission);
            access.setAccessStatus(1);
            access.setGrantedByUserId(issuerUserId);
            accessMapper.updateById(access);
        } else {
            access = new ProfileAccess();
            access.setProfileId(profileId);
            access.setUserId(userId);
            access.setPermissionCode(permission);
            access.setGrantedByUserId(issuerUserId);
            access.setAccessStatus(1);
            accessMapper.insert(access);
        }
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
                    null, null, 1));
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
        access.setPermissionCode(permission);
        accessMapper.updateById(access);
        return buildMemberView(access, profileMapper.selectById(profileId));
    }

    // ------------------------------ helpers ----------------------------------

    private InvitationPayload parseInvitation(String code) {
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(jwtUtil.key())
                    .build()
                    .parseClaimsJws(code)
                    .getBody();
            return new InvitationPayload(
                    Long.valueOf(claims.getSubject()),
                    claims.get("profileId", Long.class),
                    claims.get("permission", String.class));
        } catch (ExpiredJwtException e) {
            throw new BizException(ErrorCode.VALIDATION, "邀请码已过期，请联系持有人重新生成");
        } catch (MalformedJwtException | UnsupportedJwtException | SignatureException e) {
            throw new BizException(ErrorCode.VALIDATION, "邀请码无效");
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
                access.getAccessStatus());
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

    private record InvitationPayload(Long issuerUserId, Long profileId, String permissionCode) {}
}
