package com.hnucm.allergy.profile;

import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.mapper.AllergenMapper;
import com.hnucm.allergy.mapper.ProfileAccessMapper;
import com.hnucm.allergy.mapper.ProfileAllergyMapper;
import com.hnucm.allergy.mapper.UserProfileMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock
    private UserProfileMapper profileMapper;
    @Mock
    private ProfileAccessMapper accessMapper;
    @Mock
    private ProfileAllergyMapper allergyMapper;
    @Mock
    private AllergenMapper allergenMapper;

    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        profileService = new ProfileService(profileMapper, accessMapper, allergyMapper, allergenMapper);
    }

    @Test
    void ownerShouldGetOwnerPermission() {
        UserProfile profile = profile(10L, 2L);
        when(profileMapper.selectById(10L)).thenReturn(profile);

        assertThat(profileService.requireAccess(2L, 10L, true)).isEqualTo("OWNER");
    }

    @Test
    void strangerShouldBeForbidden() {
        when(profileMapper.selectById(10L)).thenReturn(profile(10L, 2L));
        when(accessMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> profileService.requireAccess(3L, 10L, false))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void viewPermissionShouldNotAllowEdit() {
        when(profileMapper.selectById(10L)).thenReturn(profile(10L, 2L));
        ProfileAccess access = new ProfileAccess();
        access.setProfileId(10L);
        access.setUserId(3L);
        access.setPermissionCode("VIEW");
        access.setAccessStatus(1);
        when(accessMapper.selectOne(any())).thenReturn(access);

        assertThatThrownBy(() -> profileService.requireAccess(3L, 10L, true))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void missingProfileShouldBeNotFound() {
        when(profileMapper.selectById(99L)).thenReturn(null);
        assertThatThrownBy(() -> profileService.requireAccess(2L, 99L, false))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    private UserProfile profile(Long id, Long ownerId) {
        UserProfile profile = new UserProfile();
        profile.setProfileId(id);
        profile.setOwnerUserId(ownerId);
        profile.setProfileStatus(1);
        return profile;
    }
}
