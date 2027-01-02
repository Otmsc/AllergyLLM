package com.allergyllm.platform.family;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.family.dto.AcceptInvitationRequest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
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
    @Mock private FamilyInvitationMapper invitationMapper;
    @Mock(lenient = true) private FamilyActivityService activityService;
    private FamilyService familyService;
    private String lastCode;

    @BeforeEach
    void setUp() {
        familyService = new FamilyService(profileService, accessMapper, profileMapper, userMapper,
                invitationMapper, activityService);
        // 邀请码原子消费 update 默认成功；个别用例可覆盖为 0 模拟并发已被他人消费
        lenient().when(invitationMapper.update(any(), any())).thenReturn(1);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** 生成邀请并让 mock 的 selectOne 返回对应库行（模拟真实落库）。 */
    private FamilyInvitation issuedInvite(Long ownerId, Long profileId, String permission) {
        when(profileMapper.selectById(profileId)).thenReturn(profile(profileId, ownerId));
        InvitationView view = familyService.createInvitation(ownerId, profileId,
                new InvitationRequest(permission, null, null, null));
        lastCode = view.inviteCode();
        ArgumentCaptor<FamilyInvitation> captor = ArgumentCaptor.forClass(FamilyInvitation.class);
        verify(invitationMapper).insert(captor.capture());
        FamilyInvitation row = captor.getValue();
        row.setInvitationId(1L);
        lenient().when(invitationMapper.selectOne(any())).thenReturn(row);
        return row;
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
        assertThatThrownBy(() -> familyService.createInvitation(99L, 7L, new InvitationRequest("VIEW", null, null, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void createInvitationShouldBeOpaqueTokenNotJwt() {
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));
        InvitationView view = familyService.createInvitation(2L, 7L, new InvitationRequest(null, null, null, null));
        assertThat(view.permissionCode()).isEqualTo("VIEW");
        assertThat(view.profileId()).isEqualTo(7L);
        assertThat(view.profileName()).isEqualTo("档案-7");
        assertThat(view.expireSeconds()).isEqualTo(7L * 24 * 3600);
        // DEC-076：不透明随机码（无 JWT 三段结构），库内仅存哈希
        assertThat(view.inviteCode()).doesNotContain(".");
        assertThat(view.inviteCode().length()).isGreaterThanOrEqualTo(40);
        ArgumentCaptor<FamilyInvitation> captor = ArgumentCaptor.forClass(FamilyInvitation.class);
        verify(invitationMapper).insert(captor.capture());
        assertThat(captor.getValue().getTokenHash()).isEqualTo(sha256(view.inviteCode()));
        assertThat(captor.getValue().getExpiresAt()).isAfter(LocalDateTime.now().plusDays(6));
    }

    @Test
    void acceptInvitationShouldRejectSelfInvitation() {
        issuedInvite(5L, 8L, "VIEW");
        assertThatThrownBy(() -> familyService.acceptInvitation(5L, new AcceptInvitationRequest(lastCode)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不能使用自己生成的邀请码")
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        // 自邀被拒时不得消费邀请码、不得写入授权
        verify(invitationMapper, never()).update(any(), any());
        verify(accessMapper, never()).insert(any(ProfileAccess.class));
    }

    @Test
    void acceptInvitationShouldInsertAccessRecordAndConsumeInvite() {
        issuedInvite(2L, 7L, "VIEW");
        when(accessMapper.selectOne(any())).thenReturn(null);
        ArgumentCaptor<ProfileAccess> captor = ArgumentCaptor.forClass(ProfileAccess.class);

        familyService.acceptInvitation(5L, new AcceptInvitationRequest(lastCode));

        verify(accessMapper).insert(captor.capture());
        ProfileAccess saved = captor.getValue();
        assertThat(saved.getProfileId()).isEqualTo(7L);
        assertThat(saved.getUserId()).isEqualTo(5L);
        assertThat(saved.getPermissionCode()).isEqualTo("VIEW");
        assertThat(saved.getGrantedByUserId()).isEqualTo(2L);
        assertThat(saved.getAccessStatus()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<FamilyInvitation>> invCaptor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper.class);
        verify(invitationMapper).update(isNull(), invCaptor.capture());
        assertThat(invCaptor.getValue().getSqlSet())
                .contains("accepted_at")
                .contains("accepted_by_user_id");
    }

    @Test
    void acceptAsActiveMemberShouldBeRejectedWithoutConsumingInvite() {
        issuedInvite(2L, 7L, "VIEW");
        ProfileAccess active = new ProfileAccess();
        active.setAccessId(20L);
        active.setProfileId(7L);
        active.setUserId(5L);
        active.setPermissionCode("VIEW");
        active.setAccessStatus(1);
        when(accessMapper.selectOne(any())).thenReturn(active);

        assertThatThrownBy(() -> familyService.acceptInvitation(5L, new AcceptInvitationRequest(lastCode)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已经是该档案的家庭成员")
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(invitationMapper, never()).update(any(), any());
        verify(accessMapper, never()).insert(any(ProfileAccess.class));
        verify(accessMapper, never()).updateById(any(ProfileAccess.class));
    }

    @Test
    void acceptWhenConcurrentClaimLostShouldBeRejected() {
        issuedInvite(2L, 7L, "VIEW");
        when(accessMapper.selectOne(any())).thenReturn(null);
        when(invitationMapper.update(any(), any())).thenReturn(0);
        FamilyInvitation latest = new FamilyInvitation();
        latest.setInvitationId(1L);
        latest.setAcceptedAt(LocalDateTime.now());
        when(invitationMapper.selectById(1L)).thenReturn(latest);

        assertThatThrownBy(() -> familyService.acceptInvitation(5L, new AcceptInvitationRequest(lastCode)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已被使用")
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(accessMapper, never()).insert(any(ProfileAccess.class));
        verify(accessMapper, never()).updateById(any(ProfileAccess.class));
    }

    @Test
    void acceptRevokedMemberWithFreshInviteCanRejoin() {
        issuedInvite(2L, 7L, "EDIT");
        ProfileAccess existing = new ProfileAccess();
        existing.setAccessId(100L);
        existing.setProfileId(7L);
        existing.setUserId(5L);
        existing.setPermissionCode("VIEW");
        existing.setAccessStatus(0); // 曾被撤销，凭持有人新邀请可重新加入
        when(accessMapper.selectOne(any())).thenReturn(existing);

        familyService.acceptInvitation(5L, new AcceptInvitationRequest(lastCode));

        verify(accessMapper).updateById(existing);
        assertThat(existing.getPermissionCode()).isEqualTo("EDIT");
        assertThat(existing.getAccessStatus()).isEqualTo(1);
    }

    @Test
    void acceptReplayedInvitationShouldBeRejected() {
        FamilyInvitation row = issuedInvite(2L, 7L, "VIEW");
        when(accessMapper.selectOne(any())).thenReturn(null);
        familyService.acceptInvitation(5L, new AcceptInvitationRequest(lastCode));
        // 接受后库行已置 acceptedAt（一次性），重放同码必须拒绝
        row.setAcceptedAt(LocalDateTime.now());
        row.setAcceptedByUserId(5L);

        assertThatThrownBy(() -> familyService.acceptInvitation(6L, new AcceptInvitationRequest(lastCode)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void acceptRevokedInvitationShouldBeRejected() {
        FamilyInvitation row = issuedInvite(2L, 7L, "VIEW");
        row.setRevokedAt(LocalDateTime.now());

        assertThatThrownBy(() -> familyService.acceptInvitation(5L, new AcceptInvitationRequest(lastCode)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void acceptExpiredInvitationShouldBeRejected() {
        FamilyInvitation row = issuedInvite(2L, 7L, "VIEW");
        row.setExpiresAt(LocalDateTime.now().minusMinutes(1));

        assertThatThrownBy(() -> familyService.acceptInvitation(5L, new AcceptInvitationRequest(lastCode)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void acceptUnknownInvitationShouldBeRejected() {
        when(invitationMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> familyService.acceptInvitation(5L, new AcceptInvitationRequest("not-a-real-code")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void revokeOwnerCanRevokeAndInvalidateUnusedInvites() {
        ProfileAccess access = new ProfileAccess();
        access.setAccessId(10L);
        access.setProfileId(7L);
        access.setUserId(5L);
        access.setAccessStatus(1);
        when(accessMapper.selectById(10L)).thenReturn(access);
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));

        familyService.revoke(2L, 10L);

        verify(accessMapper).update(any(), any());
        verify(invitationMapper).update(any(), any());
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
        InvitationRequest request = new InvitationRequest("ADMIN", null, null, null);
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

    @Test
    void acceptInvitationShouldInheritInvitationExpiry() {
        FamilyInvitation invite = issuedInvite(2L, 7L, "EDIT");
        when(accessMapper.selectOne(any())).thenReturn(null);
        ArgumentCaptor<ProfileAccess> captor = ArgumentCaptor.forClass(ProfileAccess.class);

        var view = familyService.acceptInvitation(5L, new AcceptInvitationRequest(lastCode));

        verify(accessMapper).insert(captor.capture());
        assertThat(captor.getValue().getExpiresAt()).isEqualTo(invite.getExpiresAt());
        assertThat(view.expiresAt()).isEqualTo(invite.getExpiresAt());
        assertThat(view.expired()).isFalse();
        assertThat(view.permissionCode()).isEqualTo("EDIT");
    }

    @Test
    void updateExpiryShouldSetAndClearExpiry() {
        ProfileAccess access = memberAccess(10L);
        when(accessMapper.selectOne(any())).thenReturn(access);
        when(profileMapper.selectById(7L)).thenReturn(profile(7L, 2L));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(5L, "家属"), user(2L, "owner")));

        var view = familyService.updateExpiry(2L, 7L, 10L, 168L);

        verify(accessMapper).update(any(), any());
        assertThat(view.expiresAt()).isAfter(LocalDateTime.now().plusHours(167));
        assertThat(view.expired()).isFalse();

        var cleared = familyService.updateExpiry(2L, 7L, 10L, 0L);
        assertThat(cleared.expiresAt()).isNull();
        assertThat(cleared.expired()).isFalse();
    }

    @Test
    void updateExpiryShouldRejectStranger() {
        doThrow(new BizException(ErrorCode.FORBIDDEN, "仅档案所有者")).when(profileService)
                .requireOwner(99L, 7L);
        assertThatThrownBy(() -> familyService.updateExpiry(99L, 7L, 10L, 24L))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        verify(accessMapper, never()).update(any(), any());
    }
}
