package com.allergyllm.platform.profile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.ProfileAccessMapper;
import com.allergyllm.platform.mapper.ProfileAllergyMapper;
import com.allergyllm.platform.mapper.ScreeningDetailMapper;
import com.allergyllm.platform.mapper.UserProfileMapper;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.profile.dto.AllergyRequest;
import com.allergyllm.platform.screening.ScreeningDetail;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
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
    @Mock
    private ScreeningDetailMapper screeningDetailMapper;
    @Mock
    private com.allergyllm.platform.consent.ConsentService consentService;
    @Mock
    private com.allergyllm.platform.family.FamilyActivityService activityService;

    private ProfileService profileService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(
                new MybatisConfiguration(), "profile-service-test");
        TableInfoHelper.initTableInfo(assistant, ScreeningDetail.class);
        TableInfoHelper.initTableInfo(assistant, UserProfile.class);
    }

    @BeforeEach
    void setUp() {
        profileService = new ProfileService(profileMapper, accessMapper, allergyMapper, allergenMapper,
                screeningDetailMapper, consentService, activityService);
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

    @Test
    void deleteAllergyShouldDetachScreeningDetailsBeforeDelete() {
        when(profileMapper.selectById(10L)).thenReturn(profile(10L, 2L));
        ProfileAllergy existing = new ProfileAllergy();
        existing.setProfileAllergyId(5L);
        existing.setProfileId(10L);
        when(allergyMapper.selectById(5L)).thenReturn(existing);

        profileService.deleteAllergy(2L, 10L, 5L);

        // BUG-058 回归：必须先置空 screening_detail 引用，再删除过敏记录
        InOrder order = inOrder(screeningDetailMapper, allergyMapper);
        order.verify(screeningDetailMapper).update(isNull(), any());
        order.verify(allergyMapper).deleteById(5L);
    }

    private UserProfile profile(Long id, Long ownerId) {
        UserProfile profile = new UserProfile();
        profile.setProfileId(id);
        profile.setOwnerUserId(ownerId);
        profile.setProfileStatus(1);
        return profile;
    }

    @Test
    void expiredShareShouldBeForbidden() {
        when(profileMapper.selectById(10L)).thenReturn(profile(10L, 2L));
        ProfileAccess access = new ProfileAccess();
        access.setProfileId(10L);
        access.setUserId(3L);
        access.setPermissionCode("VIEW");
        access.setAccessStatus(1);
        access.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        when(accessMapper.selectOne(any())).thenReturn(access);

        assertThatThrownBy(() -> profileService.requireAccess(3L, 10L, false))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("过期")
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void addAllergyShouldRecordFamilyActivity() {
        when(profileMapper.selectById(10L)).thenReturn(profile(10L, 2L));
        Allergen allergen = new Allergen();
        allergen.setAllergenId(3L);
        allergen.setStandardName("青霉素类");
        when(allergenMapper.selectById(3L)).thenReturn(allergen);
        when(allergyMapper.insert(any(ProfileAllergy.class))).thenReturn(1);

        profileService.addAllergy(2L, 10L, new AllergyRequest(3L, "皮疹", "HIGH", "CONFIRMED",
                "CLINICAL_RECORD", LocalDate.of(2026, 5, 1), null));

        verify(activityService).record(eq(10L), eq(2L), eq("OWNER"), eq("ALLERGY_CREATE"),
                eq("ALLERGY"), any(), contains("青霉素类"));
    }
}
