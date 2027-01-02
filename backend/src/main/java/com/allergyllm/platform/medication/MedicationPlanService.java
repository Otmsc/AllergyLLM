package com.allergyllm.platform.medication;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.consent.ConsentService;
import com.allergyllm.platform.family.FamilyActivityService;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.MedicationPlanLogMapper;
import com.allergyllm.platform.mapper.MedicationPlanMapper;
import com.allergyllm.platform.medication.dto.AdherenceDayView;
import com.allergyllm.platform.medication.dto.AdherenceView;
import com.allergyllm.platform.medication.dto.MedicationPlanRequest;
import com.allergyllm.platform.medication.dto.MedicationPlanView;
import com.allergyllm.platform.medication.dto.PlanLogRequest;
import com.allergyllm.platform.medication.dto.PlanLogView;
import com.allergyllm.platform.medication.dto.PlanSlotView;
import com.allergyllm.platform.medication.dto.ReminderIcsView;
import com.allergyllm.platform.medication.dto.ReminderPreferenceRequest;
import com.allergyllm.platform.medication.dto.ReminderSlotView;
import com.allergyllm.platform.medication.dto.TodayPlanView;
import com.allergyllm.platform.medication.dto.TodayView;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 用药计划与打卡（DEC-082 方案 1）。
 * 计划内容完全由用户/授权照护者自行录入，系统只做整理、提醒与打卡记录，不生成剂量或用药建议。
 */
@Service
public class MedicationPlanService {

    private static final Set<String> PLAN_STATUSES = Set.of("ACTIVE", "STOPPED", "COMPLETED");
    private static final Set<String> LOG_STATUSES = Set.of("TAKEN", "SKIPPED");
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_TIMES_PER_DAY = 6;
    private static final int MAX_ADHERENCE_DAYS = 31;
    private static final int MAX_REMINDER_DAYS = 31;
    private static final String DEFAULT_TIMES = "08:00";
    private static final DateTimeFormatter MINUTE_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter ICS_LOCAL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final DateTimeFormatter ICS_UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final Map<Integer, String> DEFAULT_SCHEDULES = Map.of(
            1, "08:00",
            2, "08:00,20:00",
            3, "08:00,12:00,18:00",
            4, "08:00,12:00,18:00,21:00");

    private final ProfileService profileService;
    private final ConsentService consentService;
    private final MedicationPlanMapper planMapper;
    private final MedicationPlanLogMapper logMapper;
    private final DrugMapper drugMapper;
    private final FamilyActivityService activityService;

    public MedicationPlanService(ProfileService profileService, ConsentService consentService,
                                 MedicationPlanMapper planMapper, MedicationPlanLogMapper logMapper,
                                 DrugMapper drugMapper, FamilyActivityService activityService) {
        this.profileService = profileService;
        this.consentService = consentService;
        this.planMapper = planMapper;
        this.logMapper = logMapper;
        this.drugMapper = drugMapper;
        this.activityService = activityService;
    }

    public PageView<MedicationPlanView> list(Long userId, Long profileId, String status, int page, int size) {
        profileService.requireAccess(userId, profileId, false);
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedStatus = null;
        if (status != null && !status.isBlank()) {
            normalizedStatus = status.trim().toUpperCase(Locale.ROOT);
            if (!PLAN_STATUSES.contains(normalizedStatus)) {
                throw new BizException(ErrorCode.VALIDATION, "planStatus 取值不合法");
            }
        }
        IPage<MedicationPlan> result = planMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<MedicationPlan>lambdaQuery()
                        .eq(MedicationPlan::getProfileId, profileId)
                        .eq(normalizedStatus != null, MedicationPlan::getPlanStatus, normalizedStatus)
                        .orderByAsc(MedicationPlan::getPlanStatus)
                        .orderByDesc(MedicationPlan::getCreatedAt)
                        .orderByDesc(MedicationPlan::getPlanId));
        List<MedicationPlanView> items = result.getRecords().stream()
                .map(MedicationPlanView::from).toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    @Transactional
    public MedicationPlanView create(Long userId, Long profileId, MedicationPlanRequest request) {
        String role = profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        MedicationPlan plan = new MedicationPlan();
        applyFields(plan, request, true);
        plan.setProfileId(profileId);
        plan.setCreatedBy(userId);
        // DEC-105：默认开启应用内提醒；手机闹钟由用户在保存后确认，默认未设置
        plan.setReminderEnabled(1);
        plan.setAlarmEnabled(0);
        LocalDateTime now = LocalDateTime.now();
        plan.setCreatedAt(now);
        plan.setUpdatedAt(now);
        planMapper.insert(plan);
        activityService.record(profileId, userId, role, "PLAN_CREATE", "PLAN", plan.getPlanId(),
                "新建用药计划：" + plan.getDrugNameSnapshot() + "（" + plan.getScheduleTimes() + "）");
        return MedicationPlanView.from(plan);
    }

    @Transactional
    public MedicationPlanView update(Long userId, Long profileId, Long planId, MedicationPlanRequest request) {
        String role = profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        MedicationPlan plan = requirePlan(profileId, planId);
        applyFields(plan, request, false);
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
        activityService.record(profileId, userId, role, "PLAN_UPDATE", "PLAN", planId,
                "更新用药计划：" + plan.getDrugNameSnapshot() + "（" + plan.getScheduleTimes() + "）");
        return MedicationPlanView.from(plan);
    }

    @Transactional
    public MedicationPlanView updateStatus(Long userId, Long profileId, Long planId, String planStatus) {
        String role = profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        String status = requireEnum(planStatus, PLAN_STATUSES, "planStatus");
        MedicationPlan plan = requirePlan(profileId, planId);
        plan.setPlanStatus(status);
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
        activityService.record(profileId, userId, role, "PLAN_STATUS", "PLAN", planId,
                (status.equals("ACTIVE") ? "恢复" : status.equals("STOPPED") ? "停用" : "完成")
                        + "用药计划：" + plan.getDrugNameSnapshot());
        return MedicationPlanView.from(plan);
    }

    @Transactional
    public void delete(Long userId, Long profileId, Long planId) {
        String role = profileService.requireAccess(userId, profileId, true);
        MedicationPlan plan = requirePlan(profileId, planId);
        logMapper.delete(Wrappers.<MedicationPlanLog>lambdaQuery().eq(MedicationPlanLog::getPlanId, planId));
        planMapper.deleteById(planId);
        activityService.record(profileId, userId, role, "PLAN_DELETE", "PLAN", planId,
                "删除用药计划：" + plan.getDrugNameSnapshot());
    }

    /**
     * 指定日期的用药待办清单：只返回有效期覆盖该日且状态为 ACTIVE 的计划；
     * 已打勾返回 TAKEN/SKIPPED，过期未打勾返回 MISSED，当天/未来未打勾返回 PENDING。
     */
    public TodayView today(Long userId, Long profileId, LocalDate date) {
        profileService.requireAccess(userId, profileId, false);
        LocalDate target = date == null ? LocalDate.now() : date;
        LocalDate today = LocalDate.now();
        List<MedicationPlan> plans = planMapper.selectList(Wrappers.<MedicationPlan>lambdaQuery()
                .eq(MedicationPlan::getProfileId, profileId)
                .eq(MedicationPlan::getPlanStatus, "ACTIVE")
                .le(MedicationPlan::getStartDate, target)
                .and(w -> w.isNull(MedicationPlan::getEndDate).or().ge(MedicationPlan::getEndDate, target))
                .orderByAsc(MedicationPlan::getStartDate)
                .orderByAsc(MedicationPlan::getPlanId));
        List<MedicationPlanLog> logs = logMapper.selectList(Wrappers.<MedicationPlanLog>lambdaQuery()
                .eq(MedicationPlanLog::getProfileId, profileId)
                .eq(MedicationPlanLog::getPlanDate, target));
        Map<String, MedicationPlanLog> logIndex = new HashMap<>();
        for (MedicationPlanLog log : logs) {
            logIndex.put(logKey(log.getPlanId(), log.getSlotTime()), log);
        }

        int totalSlots = 0;
        int takenSlots = 0;
        int skippedSlots = 0;
        int pendingSlots = 0;
        int missedSlots = 0;
        List<TodayPlanView> planViews = new ArrayList<>();
        for (MedicationPlan plan : plans) {
            List<String> times = MedicationPlanView.splitTimes(plan.getScheduleTimes());
            List<PlanSlotView> slots = new ArrayList<>();
            int taken = 0;
            int skipped = 0;
            int pending = 0;
            int missed = 0;
            for (String slotTime : times) {
                MedicationPlanLog log = logIndex.get(logKey(plan.getPlanId(), slotTime));
                String status;
                if (log != null) {
                    status = log.getLogStatus();
                } else if (target.isBefore(today)) {
                    status = "MISSED";
                } else {
                    status = "PENDING";
                }
                switch (status) {
                    case "TAKEN" -> taken++;
                    case "SKIPPED" -> skipped++;
                    case "MISSED" -> missed++;
                    default -> pending++;
                }
                slots.add(new PlanSlotView(log == null ? null : log.getLogId(), slotTime, status,
                        log == null ? null : log.getNote(),
                        log == null ? null : log.getUpdatedAt()));
            }
            totalSlots += slots.size();
            takenSlots += taken;
            skippedSlots += skipped;
            pendingSlots += pending;
            missedSlots += missed;
            planViews.add(new TodayPlanView(MedicationPlanView.from(plan), slots, taken, skipped,
                    pending, missed, slots.size()));
        }
        int rate = totalSlots == 0 ? 0 : (int) Math.round(takenSlots * 100.0 / totalSlots);
        return new TodayView(target, totalSlots, takenSlots, skippedSlots, pendingSlots, missedSlots,
                rate, planViews);
    }

    @Transactional
    public PlanLogView logDose(Long userId, Long profileId, Long planId, PlanLogRequest request) {
        String role = profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        MedicationPlan plan = requirePlan(profileId, planId);
        if (!"ACTIVE".equals(plan.getPlanStatus())) {
            throw new BizException(ErrorCode.VALIDATION, "仅进行中的用药计划可打卡");
        }
        LocalDate today = LocalDate.now();
        LocalDate date = request.date() == null ? today : request.date();
        if (date.isAfter(today)) {
            throw new BizException(ErrorCode.VALIDATION, "不能为未来日期打卡");
        }
        if (date.isBefore(plan.getStartDate())
                || (plan.getEndDate() != null && date.isAfter(plan.getEndDate()))) {
            throw new BizException(ErrorCode.VALIDATION, "打卡日期不在用药计划范围内");
        }
        String slotTime = normalizeSlotTime(request.slotTime());
        List<String> times = MedicationPlanView.splitTimes(plan.getScheduleTimes());
        if (!times.contains(slotTime)) {
            throw new BizException(ErrorCode.VALIDATION, "该时间点不在用药计划内");
        }
        String status = request.logStatus() == null || request.logStatus().isBlank()
                ? "TAKEN" : requireEnum(request.logStatus(), LOG_STATUSES, "logStatus");
        String note = trimToNull(request.note());
        LocalDateTime now = LocalDateTime.now();
        MedicationPlanLog existing = logMapper.selectOne(Wrappers.<MedicationPlanLog>lambdaQuery()
                .eq(MedicationPlanLog::getPlanId, planId)
                .eq(MedicationPlanLog::getPlanDate, date)
                .eq(MedicationPlanLog::getSlotTime, slotTime));
        MedicationPlanLog log;
        boolean created = existing == null;
        if (existing != null) {
            existing.setLogStatus(status);
            existing.setNote(note);
            existing.setRecordedBy(userId);
            existing.setUpdatedAt(now);
            logMapper.updateById(existing);
            log = existing;
        } else {
            log = new MedicationPlanLog();
            log.setPlanId(planId);
            log.setProfileId(profileId);
            log.setPlanDate(date);
            log.setSlotTime(slotTime);
            log.setLogStatus(status);
            log.setNote(note);
            log.setRecordedBy(userId);
            log.setCreatedAt(now);
            log.setUpdatedAt(now);
            logMapper.insert(log);
        }
        activityService.record(profileId, userId, role, "PLAN_LOG", "PLAN", planId,
                (created ? "记录" : "更新") + "用药打卡：" + plan.getDrugNameSnapshot() + " "
                        + date + " " + slotTime + " " + ("TAKEN".equals(status) ? "已服用" : "已跳过"));
        return PlanLogView.from(log);
    }

    @Transactional
    public void undoLog(Long userId, Long profileId, Long planId, LocalDate date, String slotTime) {
        String role = profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        MedicationPlan plan = requirePlan(profileId, planId);
        LocalDate target = date == null ? LocalDate.now() : date;
        String slot = normalizeSlotTime(slotTime);
        MedicationPlanLog existing = logMapper.selectOne(Wrappers.<MedicationPlanLog>lambdaQuery()
                .eq(MedicationPlanLog::getPlanId, planId)
                .eq(MedicationPlanLog::getPlanDate, target)
                .eq(MedicationPlanLog::getSlotTime, slot));
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "该时间点尚未打卡");
        }
        logMapper.deleteById(existing.getLogId());
        activityService.record(profileId, userId, role, "PLAN_LOG_UNDO", "PLAN", planId,
                "撤销用药打卡：" + plan.getDrugNameSnapshot() + " " + target + " " + slot);
    }

    /**
     * 最近 N 天依从性（按计划时间点统计已服/跳过/漏服/待服）。
     * 依从率按“已到期时间点”（计划数 - 今日待服）计算，无到期时间点则为 0。
     */
    public AdherenceView adherence(Long userId, Long profileId, int days) {
        profileService.requireAccess(userId, profileId, false);
        int span = Math.min(Math.max(days, 1), MAX_ADHERENCE_DAYS);
        LocalDate today = LocalDate.now();
        LocalDate from = today.minusDays(span - 1L);
        List<MedicationPlan> plans = planMapper.selectList(Wrappers.<MedicationPlan>lambdaQuery()
                .eq(MedicationPlan::getProfileId, profileId)
                .le(MedicationPlan::getStartDate, today)
                .and(w -> w.isNull(MedicationPlan::getEndDate).or().ge(MedicationPlan::getEndDate, from)));
        List<MedicationPlanLog> logs = logMapper.selectList(Wrappers.<MedicationPlanLog>lambdaQuery()
                .eq(MedicationPlanLog::getProfileId, profileId)
                .ge(MedicationPlanLog::getPlanDate, from)
                .le(MedicationPlanLog::getPlanDate, today));
        Map<String, String> logStatus = new HashMap<>();
        for (MedicationPlanLog log : logs) {
            logStatus.put(logKey(log.getPlanId(), log.getSlotTime()) + "|" + log.getPlanDate(),
                    log.getLogStatus());
        }
        int totalPlanned = 0;
        int totalTaken = 0;
        int totalSkipped = 0;
        int totalMissed = 0;
        int totalPending = 0;
        List<AdherenceDayView> items = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(today); day = day.plusDays(1)) {
            int planned = 0;
            int taken = 0;
            int skipped = 0;
            int missed = 0;
            int pending = 0;
            for (MedicationPlan plan : plans) {
                if (day.isBefore(plan.getStartDate())
                        || (plan.getEndDate() != null && day.isAfter(plan.getEndDate()))) {
                    continue;
                }
                for (String slot : MedicationPlanView.splitTimes(plan.getScheduleTimes())) {
                    planned++;
                    String st = logStatus.get(logKey(plan.getPlanId(), slot) + "|" + day);
                    if ("TAKEN".equals(st)) {
                        taken++;
                    } else if ("SKIPPED".equals(st)) {
                        skipped++;
                    } else if (day.isBefore(today)) {
                        missed++;
                    } else {
                        pending++;
                    }
                }
            }
            totalPlanned += planned;
            totalTaken += taken;
            totalSkipped += skipped;
            totalMissed += missed;
            totalPending += pending;
            items.add(new AdherenceDayView(day, planned, taken, skipped, missed, pending));
        }
        int due = totalPlanned - totalPending;
        int rate = due <= 0 ? 0 : (int) Math.round(totalTaken * 100.0 / due);
        return new AdherenceView(span, totalPlanned, totalTaken, totalSkipped, totalMissed, totalPending,
                rate, items);
    }

    /**
     * DEC-105：未来 N 天的用药提醒点（Web 系统通知 / 安卓本地通知共用）。
     * 只包含开启提醒且状态为 ACTIVE 的计划；不包含任何剂量建议。
     */
    public List<ReminderSlotView> reminderSchedule(Long userId, Long profileId, int days) {
        profileService.requireAccess(userId, profileId, false);
        int span = Math.min(Math.max(days, 1), 7);
        LocalDate today = LocalDate.now();
        LocalDate until = today.plusDays(span);
        List<MedicationPlan> plans = planMapper.selectList(Wrappers.<MedicationPlan>lambdaQuery()
                .eq(MedicationPlan::getProfileId, profileId)
                .eq(MedicationPlan::getPlanStatus, "ACTIVE")
                .le(MedicationPlan::getStartDate, until)
                .and(w -> w.isNull(MedicationPlan::getEndDate).or().ge(MedicationPlan::getEndDate, today))
                .orderByAsc(MedicationPlan::getPlanId));
        List<ReminderSlotView> slots = new ArrayList<>();
        for (MedicationPlan plan : plans) {
            if (plan.getReminderEnabled() != null && plan.getReminderEnabled() == 0) {
                continue;
            }
            List<String> times = MedicationPlanView.splitTimes(plan.getScheduleTimes());
            for (LocalDate day = today; !day.isAfter(until); day = day.plusDays(1)) {
                if (day.isBefore(plan.getStartDate())
                        || (plan.getEndDate() != null && day.isAfter(plan.getEndDate()))) {
                    continue;
                }
                for (String slot : times) {
                    LocalTime time = LocalTime.parse(slot, MINUTE_FORMAT);
                    slots.add(new ReminderSlotView(plan.getPlanId(), plan.getDrugNameSnapshot(),
                            plan.getDoseDesc(), slot, LocalDateTime.of(day, time),
                            true, plan.getAlarmEnabled() != null && plan.getAlarmEnabled() != 0));
                }
            }
        }
        slots.sort(Comparator.comparing(ReminderSlotView::at));
        return slots;
    }

    /** DEC-105：更新用药计划的提醒偏好（应用内提醒开关 / 是否已设手机闹钟）。 */
    @Transactional
    public MedicationPlanView updateReminderPreference(Long userId, Long profileId, Long planId,
                                                       ReminderPreferenceRequest request) {
        profileService.requireAccess(userId, profileId, true);
        consentService.requireConsent(profileService.ownerUserId(profileId));
        MedicationPlan plan = requirePlan(profileId, planId);
        if (request.reminderEnabled() != null) {
            plan.setReminderEnabled(request.reminderEnabled() ? 1 : 0);
        }
        if (request.alarmEnabled() != null) {
            plan.setAlarmEnabled(request.alarmEnabled() ? 1 : 0);
        }
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
        return MedicationPlanView.from(plan);
    }

    /**
     * 导出未来 N 天的日历提醒（.ics 内容，由前端生成文件下载）。
     * 提醒只依据用户自己录入的用药计划，不包含任何剂量调整或用药建议。
     */
    public ReminderIcsView reminders(Long userId, Long profileId, int days) {
        profileService.requireAccess(userId, profileId, false);
        ProfileView profile = profileService.get(userId, profileId);
        int span = Math.min(Math.max(days, 1), MAX_REMINDER_DAYS);
        LocalDate today = LocalDate.now();
        LocalDate until = today.plusDays(span - 1L);
        List<MedicationPlan> plans = planMapper.selectList(Wrappers.<MedicationPlan>lambdaQuery()
                .eq(MedicationPlan::getProfileId, profileId)
                .eq(MedicationPlan::getPlanStatus, "ACTIVE")
                .le(MedicationPlan::getStartDate, until)
                .and(w -> w.isNull(MedicationPlan::getEndDate).or().ge(MedicationPlan::getEndDate, today))
                .orderByAsc(MedicationPlan::getPlanId));
        StringBuilder ics = new StringBuilder();
        ics.append("BEGIN:VCALENDAR\r\n")
                .append("VERSION:2.0\r\n")
                .append("PRODID:-//Medication Safety//Medication Plan//ZH\r\n")
                .append("CALSCALE:GREGORIAN\r\n")
                .append("METHOD:PUBLISH\r\n")
                .append("X-WR-CALNAME:").append(escapeIcs("用药提醒-" + profile.profileName())).append("\r\n")
                .append("X-WR-TIMEZONE:Asia/Shanghai\r\n");
        int events = 0;
        LocalDateTime now = LocalDateTime.now();
        String stamp = now.toInstant(ZoneOffset.UTC).atOffset(ZoneOffset.UTC)
                .format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"));
        for (MedicationPlan plan : plans) {
            List<String> times = MedicationPlanView.splitTimes(plan.getScheduleTimes());
            for (LocalDate day = today; !day.isAfter(until); day = day.plusDays(1)) {
                if (day.isBefore(plan.getStartDate())
                        || (plan.getEndDate() != null && day.isAfter(plan.getEndDate()))) {
                    continue;
                }
                for (String slot : times) {
                    LocalTime time = LocalTime.parse(slot, MINUTE_FORMAT);
                    LocalDateTime start = LocalDateTime.of(day, time);
                    LocalDateTime end = start.plusMinutes(15);
                    ics.append("BEGIN:VEVENT\r\n")
                            .append("UID:plan-").append(plan.getPlanId()).append("-")
                            .append(day.format(DateTimeFormatter.BASIC_ISO_DATE)).append("-")
                            .append(slot.replace(":", "")).append("@allergy.local\r\n")
                            .append("DTSTAMP:").append(stamp).append("\r\n")
                            .append("DTSTART;TZID=Asia/Shanghai:").append(start.format(ICS_LOCAL)).append("\r\n")
                            .append("DTEND;TZID=Asia/Shanghai:").append(end.format(ICS_LOCAL)).append("\r\n")
                            .append("SUMMARY:").append(escapeIcs("用药提醒：" + plan.getDrugNameSnapshot()))
                            .append("\r\n")
                            .append("DESCRIPTION:").append(escapeIcs(description(plan)))
                            .append("\r\n")
                            .append("BEGIN:VALARM\r\n")
                            .append("ACTION:DISPLAY\r\n")
                            .append("TRIGGER:-PT5M\r\n")
                            .append("DESCRIPTION:").append(escapeIcs("用药计划提醒")).append("\r\n")
                            .append("END:VALARM\r\n")
                            .append("END:VEVENT\r\n");
                    events++;
                }
            }
        }
        ics.append("END:VCALENDAR\r\n");
        return new ReminderIcsView("用药提醒-" + profileId + ".ics", ics.toString(), events);
    }

    // ------------------------------ helpers ----------------------------------

    private void applyFields(MedicationPlan plan, MedicationPlanRequest request, boolean creating) {
        if (request.startDate() == null) {
            throw new BizException(ErrorCode.VALIDATION, "开始日期不能为空");
        }
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new BizException(ErrorCode.VALIDATION, "结束日期不能早于开始日期");
        }
        if (request.drugId() != null) {
            Drug drug = drugMapper.selectById(request.drugId());
            if (drug == null) {
                throw new BizException(ErrorCode.VALIDATION, "药品不存在");
            }
        }
        List<String> times = normalizeTimes(request.scheduleTimes(), request.timesPerDay());
        String status = creating
                ? (request.planStatus() == null || request.planStatus().isBlank()
                    ? "ACTIVE" : requireEnum(request.planStatus(), PLAN_STATUSES, "planStatus"))
                : (request.planStatus() == null || request.planStatus().isBlank()
                    ? plan.getPlanStatus() : requireEnum(request.planStatus(), PLAN_STATUSES, "planStatus"));
        plan.setDrugId(request.drugId());
        plan.setDrugNameSnapshot(request.drugName().trim());
        plan.setDoseDesc(trimToNull(request.doseDesc()));
        plan.setFrequencyDesc(trimToNull(request.frequencyDesc()));
        plan.setTimesPerDay(times.size());
        plan.setScheduleTimes(String.join(",", times));
        plan.setStartDate(request.startDate());
        plan.setEndDate(request.endDate());
        plan.setPlanStatus(status);
        plan.setNote(trimToNull(request.note()));
    }

    private List<String> normalizeTimes(List<String> scheduleTimes, Integer timesPerDay) {
        List<String> raw = new ArrayList<>();
        if (scheduleTimes != null && !scheduleTimes.isEmpty()) {
            raw.addAll(scheduleTimes);
        } else if (timesPerDay != null) {
            if (timesPerDay < 1 || timesPerDay > MAX_TIMES_PER_DAY) {
                throw new BizException(ErrorCode.VALIDATION, "每日次数需在 1-6 之间");
            }
            String defaults = DEFAULT_SCHEDULES.get(timesPerDay);
            if (defaults == null) {
                throw new BizException(ErrorCode.VALIDATION, "每日超过 4 次时请填写具体时间点");
            }
            raw.addAll(List.of(defaults.split(",")));
        } else {
            raw.add(DEFAULT_TIMES);
        }
        if (raw.size() > MAX_TIMES_PER_DAY) {
            throw new BizException(ErrorCode.VALIDATION, "每日时间点最多 6 个");
        }
        if (timesPerDay != null && scheduleTimes != null && !scheduleTimes.isEmpty()
                && timesPerDay != raw.size()) {
            throw new BizException(ErrorCode.VALIDATION, "每日次数与时间点数量不一致");
        }
        Set<String> normalized = new TreeSet<>(Comparator.naturalOrder());
        for (String item : raw) {
            if (item == null || item.isBlank()) {
                throw new BizException(ErrorCode.VALIDATION, "时间点不能为空");
            }
            String value = item.trim();
            if (!value.matches("^([01]\\d|2[0-3]):[0-5]\\d$")) {
                throw new BizException(ErrorCode.VALIDATION, "时间点需为 HH:mm 格式");
            }
            normalized.add(value);
        }
        return new ArrayList<>(normalized);
    }

    private String normalizeSlotTime(String slotTime) {
        if (slotTime == null || !slotTime.trim().matches("^([01]\\d|2[0-3]):[0-5]\\d$")) {
            throw new BizException(ErrorCode.VALIDATION, "slotTime 需为 HH:mm 格式");
        }
        return slotTime.trim();
    }

    private MedicationPlan requirePlan(Long profileId, Long planId) {
        MedicationPlan plan = planMapper.selectById(planId);
        if (plan == null || !plan.getProfileId().equals(profileId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "用药计划不存在");
        }
        return plan;
    }

    private String requireEnum(String value, Set<String> allowed, String field) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, field + " 取值不合法");
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String logKey(Long planId, String slotTime) {
        return planId + "|" + slotTime;
    }

    private static String description(MedicationPlan plan) {
        StringBuilder sb = new StringBuilder();
        sb.append("药品：").append(plan.getDrugNameSnapshot());
        if (plan.getDoseDesc() != null) sb.append("；剂量：").append(plan.getDoseDesc());
        if (plan.getFrequencyDesc() != null) sb.append("；频次：").append(plan.getFrequencyDesc());
        sb.append("。本提醒仅依据您或家属自行录入的用药计划生成，不构成用药建议；请遵医嘱或说明书。");
        return sb.toString();
    }

    private static String escapeIcs(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r\n", "\\n").replace("\n", "\\n");
    }
}
