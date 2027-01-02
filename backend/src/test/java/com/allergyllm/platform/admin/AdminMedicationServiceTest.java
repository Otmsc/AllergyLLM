package com.allergyllm.platform.admin;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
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
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminMedicationServiceTest {

    @Mock(lenient = true) private MedicationRecordMapper medicationMapper;
    @Mock(lenient = true) private AdverseReactionMapper reactionMapper;
    @Mock(lenient = true) private UserProfileMapper profileMapper;
    @Mock(lenient = true) private SysUserMapper userMapper;

    private AdminMedicationService service;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(
                new MybatisConfiguration(), "admin-medication-test");
        TableInfoHelper.initTableInfo(assistant, MedicationRecord.class);
    }

    @BeforeEach
    void setUp() {
        service = new AdminMedicationService(medicationMapper, reactionMapper, profileMapper, userMapper);
    }

    @Test
    void shouldAggregateReactionsAndOwnerForPage() {
        MedicationRecord record = medication(11L, 3L, "阿莫西林胶囊");
        Page<MedicationRecord> page = new Page<>(1, 20);
        page.setRecords(List.of(record));
        page.setTotal(1);
        when(medicationMapper.selectPage(any(), any())).thenReturn(page);

        when(reactionMapper.selectList(any())).thenReturn(List.of(
                reaction(1L, 11L, "LOW", LocalDateTime.of(2026, 11, 1, 9, 0), "轻微皮疹"),
                reaction(2L, 11L, "HIGH", LocalDateTime.of(2026, 11, 3, 20, 30), "呼吸困难")));

        UserProfile profile = new UserProfile();
        profile.setProfileId(3L);
        profile.setOwnerUserId(9L);
        profile.setProfileName("张三");
        when(profileMapper.selectBatchIds(any())).thenReturn(List.of(profile));

        SysUser owner = new SysUser();
        owner.setUserId(9L);
        owner.setUsername("owner");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(owner));

        PageView<AdminMedicationView> result = service.list(null, null, null, null, 1, 20);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).hasSize(1);
        AdminMedicationView view = result.items().get(0);
        assertThat(view.medicationId()).isEqualTo(11L);
        assertThat(view.profileName()).isEqualTo("张三");
        assertThat(view.ownerUsername()).isEqualTo("owner");
        assertThat(view.reactionCount()).isEqualTo(2);
        assertThat(view.highestSeverity()).isEqualTo("HIGH");
        assertThat(view.latestReactionAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 20, 30));
        assertThat(view.latestSymptom()).isEqualTo("呼吸困难");
    }

    @Test
    void shouldApplyTimeDrugNameAndReactionFilters() {
        Page<MedicationRecord> page = new Page<>(1, 20);
        page.setRecords(List.of());
        page.setTotal(0);
        when(medicationMapper.selectPage(any(), any())).thenReturn(page);

        service.list(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                "阿莫西林", "HIGH", 1, 20);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<MedicationRecord>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(medicationMapper).selectPage(any(), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).contains("start_date", "drug_name_snapshot", "EXISTS", "severity_code");
    }


    @Test
    void shouldFilterByOwnedProfilesWhenUserIdProvided() {
        UserProfile profile = new UserProfile();
        profile.setProfileId(3L);
        profile.setOwnerUserId(9L);
        when(profileMapper.selectList(any())).thenReturn(List.of(profile));
        Page<MedicationRecord> page = new Page<>(1, 20);
        page.setRecords(List.of());
        page.setTotal(0);
        when(medicationMapper.selectPage(any(), any())).thenReturn(page);

        PageView<AdminMedicationView> result = service.list(null, null, null, null, 9L, 1, 20);

        assertThat(result.total()).isZero();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<MedicationRecord>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(medicationMapper).selectPage(any(), captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("profile_id");
    }

    @Test
    void userWithoutProfilesShouldReturnEmptyWithoutScanningMedications() {
        when(profileMapper.selectList(any())).thenReturn(List.of());

        PageView<AdminMedicationView> result = service.list(null, null, null, null, 404L, 1, 20);

        assertThat(result.total()).isZero();
        assertThat(result.items()).isEmpty();
        verify(medicationMapper, never()).selectPage(any(), any());
    }

    @Test
    void invalidReactionTypeShouldBeRejected() {
        assertThatThrownBy(() -> service.list(null, null, null, "SEVERE", 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(medicationMapper, never()).selectPage(any(), any());
    }

    @Test
    void reversedDateRangeShouldBeRejected() {
        assertThatThrownBy(() -> service.list(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1),
                null, null, 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(medicationMapper, never()).selectPage(any(), any());
    }

    private MedicationRecord medication(Long medicationId, Long profileId, String drugName) {
        MedicationRecord record = new MedicationRecord();
        record.setMedicationId(medicationId);
        record.setProfileId(profileId);
        record.setDrugNameSnapshot(drugName);
        record.setMedicationStatus("CURRENT");
        record.setStartDate(LocalDate.of(2026, 11, 1));
        record.setCreatedAt(LocalDateTime.of(2026, 11, 1, 8, 0));
        return record;
    }

    private AdverseReaction reaction(Long reactionId, Long medicationId, String severity,
                                     LocalDateTime occurredAt, String symptom) {
        AdverseReaction reaction = new AdverseReaction();
        reaction.setReactionId(reactionId);
        reaction.setMedicationId(medicationId);
        reaction.setSeverityCode(severity);
        reaction.setOccurredAt(occurredAt);
        reaction.setSymptomDesc(symptom);
        return reaction;
    }
}
