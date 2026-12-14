package com.hnucm.allergy.family;

import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.family.dto.AcceptInvitationRequest;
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
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FamilyServiceTest {

    @Mock(lenient = true) private ProfileService profileService;
    @Mock private ProfileAccessMapper accessMapper;
    @Mock(lenient = true) private UserProfileMapper profileMapper;
    @Mock(lenient = true) private SysUserMapper userMapper;
    private JwtUtil jwtUtil;
    private FamilyService familyService;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil("a".repeat(64), 2L);
        familyService = new FamilyService(profileService, accessMapper, profileMapper, userMapper, jwtUtil);
    }

    private UserProfile profile(Long id, Long ownerId) {
        UserProfile p = new UserProfile();
        p.setProfileId(id);
        p.setOwnerUserId(ownerId);
        p.setProfileName("档案-" + id);
        p.setProfileStatus(1);
        p.setRelationToOwner("SELF");
        return p;
    }

    private SysUser user(Long id, String name) {
        SysUser u = new SysUser();
        u.setUserId(id);
        u.setUsername(name);
        return u;
    }

    @Test
    void createInvitationShouldRequireOwner() {
        doThrow(new BizException(ErrorCode.FORBIDDEN, "仅档案所有者")).when(profileService)
                .requireOwner(99L, 7L);
        assertThatThrownBy(() -> familyService.createInvitation(99L, 7L, new InvitationRequest("VIEW", null, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void createInvitationShouldDefaultToView() {
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));
        InvitationView view = familyService.createInvitation(2L, 7L, new InvitationRequest(null, null, null));
        assertThat(view.permissionCode()).isEqualTo("VIEW");
        assertThat(view.profileId()).isEqualTo(7L);
        assertThat(view.profileName()).isEqualTo("档案-7");
        assertThat(view.expireSeconds()).isEqualTo(7L * 24 * 3600);
        // 是合法 JWT，能被 acceptInvitation 用同一 key 解析
        assertThat(Jwts.parserBuilder().setSigningKey(jwtUtil.key()).build()
                .parseClaimsJws(view.inviteCode()).getBody().get("profileId", Long.class)).isEqualTo(7L);
    }

    @Test
    void acceptInvitationShouldRejectSelfInvitation() {
        String code = Jwts.builder()
                .setSubject("5")
                .claim("profileId", 8L)
                .claim("permission", "VIEW")
                .setIssuedAt(java.util.Date.from(Instant.now()))
                .setExpiration(java.util.Date.from(Instant.now().plusSeconds(3600)))
                .signWith(jwtUtil.key(), SignatureAlgorithm.HS256)
                .compact();
        assertThatThrownBy(() -> familyService.acceptInvitation(5L, new AcceptInvitationRequest(code)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void acceptInvitationShouldInsertAccessRecord() {
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));
        InvitationView invite = familyService.createInvitation(2L, 7L,
                new InvitationRequest("VIEW", null, null));
        when(accessMapper.selectOne(any())).thenReturn(null);
        ArgumentCaptor<ProfileAccess> captor = ArgumentCaptor.forClass(ProfileAccess.class);

        familyService.acceptInvitation(5L, new AcceptInvitationRequest(invite.inviteCode()));

        verify(accessMapper).insert(captor.capture());
        ProfileAccess saved = captor.getValue();
        assertThat(saved.getProfileId()).isEqualTo(7L);
        assertThat(saved.getUserId()).isEqualTo(5L);
        assertThat(saved.getPermissionCode()).isEqualTo("VIEW");
        assertThat(saved.getGrantedByUserId()).isEqualTo(2L);
        assertThat(saved.getAccessStatus()).isEqualTo(1);
    }

    @Test
    void acceptInvitationShouldBeIdempotent() {
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));
        InvitationView invite = familyService.createInvitation(2L, 7L,
                new InvitationRequest("EDIT", null, null));

        ProfileAccess existing = new ProfileAccess();
        existing.setAccessId(100L);
        existing.setProfileId(7L);
        existing.setUserId(5L);
        existing.setPermissionCode("VIEW");
        existing.setAccessStatus(0); // 已撤销
        when(accessMapper.selectOne(any())).thenReturn(existing);

        familyService.acceptInvitation(5L, new AcceptInvitationRequest(invite.inviteCode()));

        verify(accessMapper).updateById(existing);
        assertThat(existing.getPermissionCode()).isEqualTo("EDIT");
        assertThat(existing.getAccessStatus()).isEqualTo(1);
    }

    @Test
    void acceptExpiredInvitationShouldBeRejected() {
        String code = Jwts.builder()
                .setSubject("2")
                .claim("profileId", 7L)
                .claim("permission", "VIEW")
                .setIssuedAt(java.util.Date.from(Instant.now().minusSeconds(2000)))
                .setExpiration(java.util.Date.from(Instant.now().minusSeconds(1000)))
                .signWith(jwtUtil.key(), SignatureAlgorithm.HS256)
                .compact();

        assertThatThrownBy(() -> familyService.acceptInvitation(5L, new AcceptInvitationRequest(code)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void acceptTamperedInvitationShouldBeRejected() {
        SecretKey otherKey = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                "x".repeat(64).getBytes(StandardCharsets.UTF_8));
        String code = Jwts.builder()
                .setSubject("2")
                .claim("profileId", 7L)
                .claim("permission", "VIEW")
                .setIssuedAt(java.util.Date.from(Instant.now()))
                .setExpiration(java.util.Date.from(Instant.now().plusSeconds(3600)))
                .signWith(otherKey, SignatureAlgorithm.HS256)
                .compact();

        assertThatThrownBy(() -> familyService.acceptInvitation(5L, new AcceptInvitationRequest(code)))
                .isInstanceOf(BizException.class);
    }

    @Test
    void revokeOwnerCanRevoke() {
        ProfileAccess access = new ProfileAccess();
        access.setAccessId(10L);
        access.setProfileId(7L);
        access.setUserId(5L);
        access.setAccessStatus(1);
        when(accessMapper.selectById(10L)).thenReturn(access);
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));

        familyService.revoke(2L, 10L);

        verify(accessMapper).update(any(), any());
    }

    @Test
    void revokeMemberCanLeave() {
        ProfileAccess access = new ProfileAccess();
        access.setAccessId(10L);
        access.setProfileId(7L);
        access.setUserId(5L);
        access.setAccessStatus(1);
        when(accessMapper.selectById(10L)).thenReturn(access);
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));

        familyService.revoke(5L, 10L);

        verify(accessMapper).update(any(), any());
    }

    @Test
    void revokeStrangerShouldBeForbidden() {
        ProfileAccess access = new ProfileAccess();
        access.setAccessId(10L);
        access.setProfileId(7L);
        access.setUserId(5L);
        access.setAccessStatus(1);
        when(accessMapper.selectById(10L)).thenReturn(access);
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));

        assertThatThrownBy(() -> familyService.revoke(99L, 10L))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        verify(accessMapper, never()).update(any(), any());
    }

    @Test
    void listMembersOwnerSeesAll() {
        when(profileService.requireAccess(2L, 7L, false)).thenReturn("OWNER");
        ProfileAccess a1 = new ProfileAccess();
        a1.setAccessId(10L);
        a1.setUserId(5L);
        a1.setProfileId(7L);
        a1.setPermissionCode("VIEW");
        a1.setAccessStatus(1);
        a1.setGrantedByUserId(2L);
        when(accessMapper.selectList(any())).thenReturn(List.of(a1));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(5L, "f家属"), user(2L, "owner")));

        var members = familyService.listMembers(2L, 7L);
        assertThat(members).hasSize(2);
        assertThat(members.get(0).permissionCode()).isEqualTo("OWNER");
        assertThat(members.get(1).userId()).isEqualTo(5L);
    }

    @Test
    void invalidPermissionShouldBeRejected() {
        InvitationRequest request = new InvitationRequest("ADMIN", null, null);
        assertThatThrownBy(() -> familyService.createInvitation(2L, 7L, request))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    // ---------------- DEC-058 家属备注 ----------------

    private ProfileAccess memberAccess(Long accessId) {
        ProfileAccess access = new ProfileAccess();
        access.setAccessId(accessId);
        access.setProfileId(7L);
        access.setUserId(5L);
        access.setPermissionCode("VIEW");
        access.setGrantedByUserId(2L);
        access.setAccessStatus(1);
        return access;
    }

    @Test
    void updateRemarkOwnerCanSet() {
        ProfileAccess access = memberAccess(10L);
        when(accessMapper.selectOne(any())).thenReturn(access);
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(5L, "家属"), user(2L, "owner")));

        var view = familyService.updateRemark(2L, 7L, 10L, "  妈妈  ");

        verify(accessMapper).update(any(), any());
        assertThat(view.memberRemark()).isEqualTo("妈妈");
        assertThat(view.username()).isEqualTo("家属");
    }

    @Test
    void updateRemarkBlankShouldClear() {
        ProfileAccess access = memberAccess(10L);
        access.setMemberRemark("旧备注");
        when(accessMapper.selectOne(any())).thenReturn(access);
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(5L, "家属"), user(2L, "owner")));

        var view = familyService.updateRemark(2L, 7L, 10L, "   ");

        verify(accessMapper).update(any(), any());
        assertThat(view.memberRemark()).isNull();
    }

    @Test
    void updateRemarkTooLongShouldBeRejected() {
        assertThatThrownBy(() -> familyService.updateRemark(2L, 7L, 10L, "长".repeat(51)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(accessMapper, never()).update(any(), any());
    }

    @Test
    void updateRemarkStrangerShouldBeForbidden() {
        doThrow(new BizException(ErrorCode.FORBIDDEN, "仅档案所有者")).when(profileService)
                .requireOwner(99L, 7L);
        assertThatThrownBy(() -> familyService.updateRemark(99L, 7L, 10L, "备注"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        verify(accessMapper, never()).update(any(), any());
    }

    @Test
    void updateRemarkMissingAccessShouldBeNotFound() {
        when(accessMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> familyService.updateRemark(2L, 7L, 404L, "备注"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
        verify(accessMapper, never()).update(any(), any());
    }
}
