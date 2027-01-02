package com.allergyllm.platform.medication;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.consent.ConsentService;
import com.allergyllm.platform.family.FamilyActivityService;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.MedicationPlanLogMapper;
import com.allergyllm.platform.mapper.MedicationPlanMapper;
import com.allergyllm.platform.medication.dto.AdherenceView;
import com.allergyllm.platform.medication.dto.MedicationPlanRequest;
import com.allergyllm.platform.medication.dto.MedicationPlanView;
import com.allergyllm.platform.medication.dto.PlanLogRequest;
import com.allergyllm.platform.medication.dto.ReminderIcsView;
import com.allergyllm.platform.medication.dto.ReminderPreferenceRequest;
import com.allergyllm.platform.medication.dto.ReminderSlotView;
import com.allergyllm.platform.medication.dto.TodayView;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MedicationPlanServiceTest {

    private static final Long USER_ID = 2L;
    private static final Long PROFILE_ID = 7L;

    @Mock private ProfileService profileService;
    @Mock private ConsentService consentService;
    @Mock private MedicationPlanMapper planMapper;
    @Mock private MedicationPlanLogMapper logMapper;
    @Mock private DrugMapper drugMapper;
    @Mock private FamilyActivityService activityService;

    private MedicationPlanService planService;

    @BeforeEach
    void setUp() {
        planService = new MedicationPlanService(profileService, consentService, planMapper,
                logMapper, drugMapper, activityService);
        when(profileService.requireAccess(USER_ID, PROFILE_ID, false)).thenReturn("OWNER");
        when(profileService.requireAccess(USER_ID, PROFILE_ID, true)).thenReturn("OWNER");
        when(profileService.ownerUserId(PROFILE_ID)).thenReturn(USER_ID);
        when(profileService.get(USER_ID, PROFILE_ID)).thenReturn(
                new ProfileView(PROFILE_ID, USER_ID, "我的档案", "SELF", null, 1, 1, "OWNER"));
    }

    private MedicationPlan plan(Long id, String times, LocalDate start, LocalDate end) {
        MedicationPlan plan = new MedicationPlan();
        plan.setPlanId(id);
        plan.setProfileId(PROFILE_ID);
        plan.setDrugNameSnapshot("阿莫西林胶囊");
        plan.setDoseDesc("0.25g×2粒");
        plan.setFrequencyDesc("每日2次");
        plan.setScheduleTimes(times);
        plan.setTimesPerDay(times.split(",").length);
        plan.setStartDate(start);
        plan.setEndDate(end);
        plan.setPlanStatus("ACTIVE");
        plan.setCreatedAt(LocalDateTime.now().minusDays(2));
        plan.setUpdatedAt(LocalDateTime.now().minusDays(2));
        return plan;
    }

    private MedicationPlanLog log(Long planId, LocalDate date, String slot, String status) {
        MedicationPlanLog log = new MedicationPlanLog();
        log.setLogId(100L);
        log.setPlanId(planId);
        log.setProfileId(PROFILE_ID);
        log.setPlanDate(date);
        log.setSlotTime(slot);
        log.setLogStatus(status);
        log.setRecordedBy(USER_ID);
        log.setCreatedAt(LocalDateTime.now());
        log.setUpdatedAt(LocalDateTime.now());
        return log;
    }

    @Test
    void todayShouldMarkTakenPendingAndMissedSlots() {
        LocalDate today = LocalDate.now();
        when(planMapper.selectList(any())).thenReturn(List.of(
                plan(10L, "08:00,20:00", today.minusDays(2), null)));
        when(logMapper.selectList(any())).thenReturn(List.of(log(10L, today, "08:00", "TAKEN")));

        TodayView todayView = planService.today(USER_ID, PROFILE_ID, today);

        assertThat(todayView.date()).isEqualTo(today);
        assertThat(todayView.plans()).hasSize(1);
        assertThat(todayView.totalSlots()).isEqualTo(2);
        assertThat(todayView.takenSlots()).isEqualTo(1);
        assertThat(todayView.pendingSlots()).isEqualTo(1);
        assertThat(todayView.missedSlots()).isZero();
        assertThat(todayView.plans().get(0).slots()).extracting("status")
                .containsExactly("TAKEN", "PENDING");

        // 昨天未打卡的 20:00 标记为漏服
        TodayView past = planService.today(USER_ID, PROFILE_ID, today.minusDays(1));
        assertThat(past.missedSlots()).isEqualTo(1);
        assertThat(past.takenSlots()).isEqualTo(1);
    }

    @Test
    void createShouldNormalizeDefaultScheduleByTimesPerDay() {
        when(planMapper.insert(any(MedicationPlan.class))).thenAnswer(invocation -> {
            MedicationPlan saved = invocation.getArgument(0);
            saved.setPlanId(21L);
            return 1;
        });
        MedicationPlanRequest request = new MedicationPlanRequest(null, " 阿莫西林胶囊 ", "0.25g",
                "饭后", 3, null, LocalDate.now(), null, null, null);

        MedicationPlanView view = planService.create(USER_ID, PROFILE_ID, request);

        assertThat(view.scheduleTimes()).containsExactly("08:00", "12:00", "18:00");
        assertThat(view.timesPerDay()).isEqualTo(3);
        assertThat(view.planStatus()).isEqualTo("ACTIVE");
        assertThat(view.drugName()).isEqualTo("阿莫西林胶囊");
        verify(activityService).record(eq(PROFILE_ID), eq(USER_ID), eq("OWNER"), eq("PLAN_CREATE"),
                eq("PLAN"), eq(21L), any());
    }

    @Test
    void createShouldRejectMismatchedTimesAndCount() {
        MedicationPlanRequest request = new MedicationPlanRequest(null, "阿莫西林胶囊", null, null,
                3, List.of("08:00", "20:00"), LocalDate.now(), null, null, null);

        assertThatThrownBy(() -> planService.create(USER_ID, PROFILE_ID, request))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(planMapper, never()).insert(any(MedicationPlan.class));
    }

    @Test
    void logDoseShouldInsertAndWriteActivity() {
        LocalDate today = LocalDate.now();
        when(planMapper.selectById(10L)).thenReturn(plan(10L, "08:00,20:00", today.minusDays(1), null));
        when(logMapper.selectOne(any())).thenReturn(null);
        when(logMapper.insert(any(MedicationPlanLog.class))).thenAnswer(invocation -> {
            MedicationPlanLog saved = invocation.getArgument(0);
            saved.setLogId(55L);
            return 1;
        });

        var view = planService.logDose(USER_ID, PROFILE_ID, 10L,
                new PlanLogRequest(today, "08:00", "TAKEN", "饭后服用"));

        assertThat(view.logId()).isEqualTo(55L);
        assertThat(view.logStatus()).isEqualTo("TAKEN");
        ArgumentCaptor<MedicationPlanLog> captor = ArgumentCaptor.forClass(MedicationPlanLog.class);
        verify(logMapper).insert(captor.capture());
        assertThat(captor.getValue().getPlanDate()).isEqualTo(today);
        assertThat(captor.getValue().getSlotTime()).isEqualTo("08:00");
        assertThat(captor.getValue().getRecordedBy()).isEqualTo(USER_ID);
        verify(activityService).record(eq(PROFILE_ID), eq(USER_ID), eq("OWNER"), eq("PLAN_LOG"),
                eq("PLAN"), eq(10L), org.mockito.ArgumentMatchers.contains("已服用"));
    }

    @Test
    void logDoseShouldUpdateExistingLog() {
        LocalDate today = LocalDate.now();
        when(planMapper.selectById(10L)).thenReturn(plan(10L, "08:00", today.minusDays(1), null));
        MedicationPlanLog existing = log(10L, today, "08:00", "TAKEN");
        existing.setLogId(66L);
        when(logMapper.selectOne(any())).thenReturn(existing);

        var view = planService.logDose(USER_ID, PROFILE_ID, 10L,
                new PlanLogRequest(today, "08:00", "SKIPPED", null));

        assertThat(view.logId()).isEqualTo(66L);
        assertThat(view.logStatus()).isEqualTo("SKIPPED");
        verify(logMapper).updateById(existing);
        verify(logMapper, never()).insert(any(MedicationPlanLog.class));
    }

    @Test
    void logDoseShouldRejectSlotNotInPlanAndFutureDate() {
        LocalDate today = LocalDate.now();
        when(planMapper.selectById(10L)).thenReturn(plan(10L, "08:00", today.minusDays(1), null));

        assertThatThrownBy(() -> planService.logDose(USER_ID, PROFILE_ID, 10L,
                new PlanLogRequest(today, "09:00", "TAKEN", null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);

        assertThatThrownBy(() -> planService.logDose(USER_ID, PROFILE_ID, 10L,
                new PlanLogRequest(today.plusDays(1), "08:00", "TAKEN", null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);

        verify(logMapper, never()).insert(any(MedicationPlanLog.class));
        verify(logMapper, never()).updateById(any(MedicationPlanLog.class));
    }

    @Test
    void undoLogShouldDeleteAndRecordActivity() {
        LocalDate today = LocalDate.now();
        when(planMapper.selectById(10L)).thenReturn(plan(10L, "08:00", today.minusDays(1), null));
        when(logMapper.selectOne(any())).thenReturn(log(10L, today, "08:00", "TAKEN"));

        planService.undoLog(USER_ID, PROFILE_ID, 10L, today, "08:00");

        verify(logMapper).deleteById(100L);
        verify(activityService).record(eq(PROFILE_ID), eq(USER_ID), eq("OWNER"), eq("PLAN_LOG_UNDO"),
                eq("PLAN"), eq(10L), any());
    }

    @Test
    void adherenceShouldComputeTakenMissedPendingAndRate() {
        LocalDate today = LocalDate.now();
        when(planMapper.selectList(any())).thenReturn(List.of(
                plan(10L, "08:00", today.minusDays(1), null)));
        when(logMapper.selectList(any())).thenReturn(List.of(
                log(10L, today.minusDays(1), "08:00", "TAKEN")));

        AdherenceView adherence = planService.adherence(USER_ID, PROFILE_ID, 2);

        assertThat(adherence.days()).isEqualTo(2);
        assertThat(adherence.planned()).isEqualTo(2);
        assertThat(adherence.taken()).isEqualTo(1);
        assertThat(adherence.pending()).isEqualTo(1);
        assertThat(adherence.missed()).isZero();
        assertThat(adherence.adherenceRate()).isEqualTo(100);
        assertThat(adherence.items()).hasSize(2);
    }

    @Test
    void remindersShouldGenerateIcsEventsWithDisclaimer() {
        when(planMapper.selectList(any())).thenReturn(List.of(
                plan(10L, "08:00", LocalDate.now().minusDays(1), null)));

        ReminderIcsView ics = planService.reminders(USER_ID, PROFILE_ID, 2);

        assertThat(ics.filename()).endsWith(".ics");
        assertThat(ics.eventCount()).isEqualTo(2);
        assertThat(ics.content()).contains("BEGIN:VCALENDAR");
        assertThat(ics.content()).contains("SUMMARY:用药提醒：阿莫西林胶囊");
        assertThat(ics.content()).contains("DTSTART;TZID=Asia/Shanghai:");
        assertThat(ics.content()).contains("不构成用药建议");
        assertThat(ics.content()).contains("END:VCALENDAR");
    }

    // ---------------- DEC-105：提醒排期与提醒偏好 ----------------

    @Test
    void reminderScheduleShouldListFutureSlotsOfActivePlansOnly() {
        LocalDate today = LocalDate.now();
        MedicationPlan active = plan(10L, "08:00,20:00", today.minusDays(1), null);
        active.setReminderEnabled(1);
        active.setAlarmEnabled(0);
        MedicationPlan muted = plan(11L, "09:00", today.minusDays(1), null);
        muted.setReminderEnabled(0);
        when(planMapper.selectList(any())).thenReturn(List.of(active, muted));

        List<ReminderSlotView> slots = planService.reminderSchedule(USER_ID, PROFILE_ID, 1);

        // 今天 + 明天 共 2 天 × 2 个时间点，关闭提醒的计划不出现
        assertThat(slots).hasSize(4);
        assertThat(slots).extracting(ReminderSlotView::planId).containsOnly(10L);
        assertThat(slots).extracting(ReminderSlotView::slotTime).containsOnly("08:00", "20:00");
        assertThat(slots.get(0).at()).isBeforeOrEqualTo(slots.get(1).at());
        assertThat(slots).allMatch(ReminderSlotView::reminderEnabled);
        assertThat(slots).noneMatch(ReminderSlotView::alarmEnabled);
    }

    @Test
    void reminderScheduleShouldClampDaysToOneWeek() {
        when(planMapper.selectList(any())).thenReturn(List.of());
        assertThat(planService.reminderSchedule(USER_ID, PROFILE_ID, 99)).isEmpty();
        verify(profileService).requireAccess(USER_ID, PROFILE_ID, false);
    }

    @Test
    void updateReminderPreferenceShouldPersistBothFlags() {
        LocalDate today = LocalDate.now();
        MedicationPlan plan = plan(10L, "08:00", today, null);
        plan.setReminderEnabled(1);
        plan.setAlarmEnabled(0);
        when(planMapper.selectById(10L)).thenReturn(plan);

        MedicationPlanView view = planService.updateReminderPreference(USER_ID, PROFILE_ID, 10L,
                new ReminderPreferenceRequest(false, true));

        assertThat(view.reminderEnabled()).isFalse();
        assertThat(view.alarmEnabled()).isTrue();
        assertThat(plan.getReminderEnabled()).isZero();
        assertThat(plan.getAlarmEnabled()).isEqualTo(1);
        verify(planMapper).updateById(plan);
    }
}
