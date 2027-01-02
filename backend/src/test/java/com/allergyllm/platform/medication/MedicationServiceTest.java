package com.allergyllm.platform.medication;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.AdverseReactionMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.MedicationRecordMapper;
import com.allergyllm.platform.medication.dto.MedicationRequest;
import com.allergyllm.platform.medication.dto.ReactionRequest;
import com.allergyllm.platform.medication.dto.ReactionView;
import com.allergyllm.platform.profile.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicationServiceTest {

    @Mock
    private ProfileService profileService;
    @Mock
    private MedicationRecordMapper medicationMapper;
    @Mock
    private AdverseReactionMapper reactionMapper;
    @Mock
    private DrugMapper drugMapper;
    @Mock
    private com.allergyllm.platform.consent.ConsentService consentService;
    @Mock
    private com.allergyllm.platform.family.FamilyActivityService activityService;

    private MedicationService medicationService;

    @BeforeEach
    void setUp() {
        medicationService = new MedicationService(profileService, medicationMapper, reactionMapper, drugMapper,
                consentService, activityService);
    }

    @Test
    void createMedicationShouldInsertWithOwnerAndDefaults() {
        MedicationRequest request = new MedicationRequest(null, " 阿莫西林胶囊 ", "0.5g",
                "每日三次", LocalDate.of(2026, 11, 1), null, null, "饭后服用");

        medicationService.createMedication(2L, 10L, request);

        verify(profileService).requireAccess(2L, 10L, true);
        ArgumentCaptor<MedicationRecord> captor = ArgumentCaptor.forClass(MedicationRecord.class);
        verify(medicationMapper).insert(captor.capture());
        MedicationRecord saved = captor.getValue();
        assertThat(saved.getProfileId()).isEqualTo(10L);
        assertThat(saved.getCreatedBy()).isEqualTo(2L);
        assertThat(saved.getDrugNameSnapshot()).isEqualTo("阿莫西林胶囊");
        assertThat(saved.getMedicationStatus()).isEqualTo("CURRENT");
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    void invalidMedicationStatusShouldBeRejected() {
        MedicationRequest request = new MedicationRequest(null, "阿莫西林胶囊", null, null,
                null, null, "TAKEN", null);

        assertThatThrownBy(() -> medicationService.createMedication(2L, 10L, request))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(medicationMapper, never()).insert(any(MedicationRecord.class));
    }

    @Test
    void endDateBeforeStartDateShouldBeRejected() {
        MedicationRequest request = new MedicationRequest(null, "阿莫西林胶囊", null, null,
                LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 1), "CURRENT", null);

        assertThatThrownBy(() -> medicationService.createMedication(2L, 10L, request))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void updateMedicationOfAnotherProfileShouldBeNotFound() {
        MedicationRecord other = medication(5L, 99L, "布洛芬");
        when(medicationMapper.selectById(5L)).thenReturn(other);
        MedicationRequest request = new MedicationRequest(null, "布洛芬", null, null,
                null, null, "CURRENT", null);

        assertThatThrownBy(() -> medicationService.updateMedication(2L, 10L, 5L, request))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void deleteMedicationShouldDetachReactionsBeforeRemoval() {
        when(medicationMapper.selectById(5L)).thenReturn(medication(5L, 10L, "布洛芬"));

        medicationService.deleteMedication(2L, 10L, 5L);

        verify(reactionMapper).update(any(), any());
        verify(medicationMapper).deleteById(5L);
    }

    @Test
    void createReactionShouldDeriveDrugNameAndDefaults() {
        when(medicationMapper.selectById(5L)).thenReturn(medication(5L, 10L, "阿莫西林胶囊"));
        ReactionRequest request = new ReactionRequest(5L, null, null, "全身皮疹",
                null, null, null, null);

        ReactionView view = medicationService.createReaction(2L, 10L, request);

        verify(profileService).requireAccess(2L, 10L, true);
        ArgumentCaptor<AdverseReaction> captor = ArgumentCaptor.forClass(AdverseReaction.class);
        verify(reactionMapper).insert(captor.capture());
        AdverseReaction saved = captor.getValue();
        assertThat(saved.getProfileId()).isEqualTo(10L);
        assertThat(saved.getDrugNameSnapshot()).isEqualTo("阿莫西林胶囊");
        assertThat(saved.getSeverityCode()).isEqualTo("UNKNOWN");
        assertThat(saved.getReportSource()).isEqualTo("USER");
        assertThat(saved.getOccurredAt()).isNotNull();
        assertThat(view.drugName()).isEqualTo("阿莫西林胶囊");
    }

    @Test
    void reactionLinkingAnotherProfilesMedicationShouldBeNotFound() {
        when(medicationMapper.selectById(5L)).thenReturn(medication(5L, 99L, "布洛芬"));
        ReactionRequest request = new ReactionRequest(5L, "布洛芬", LocalDateTime.now(),
                "皮疹", "LOW", null, "USER", null);

        assertThatThrownBy(() -> medicationService.createReaction(2L, 10L, request))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void invalidReactionSeverityShouldBeRejected() {
        ReactionRequest request = new ReactionRequest(null, "布洛芬", LocalDateTime.now(),
                "皮疹", "SEVERE", null, "USER", null);

        assertThatThrownBy(() -> medicationService.createReaction(2L, 10L, request))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(reactionMapper, never()).insert(any(AdverseReaction.class));
    }

    private MedicationRecord medication(Long id, Long profileId, String name) {
        MedicationRecord record = new MedicationRecord();
        record.setMedicationId(id);
        record.setProfileId(profileId);
        record.setDrugNameSnapshot(name);
        record.setMedicationStatus("CURRENT");
        return record;
    }
}
