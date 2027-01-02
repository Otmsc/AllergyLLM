package com.allergyllm.platform.medication;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.medication.dto.AdherenceView;
import com.allergyllm.platform.medication.dto.MedicationPlanRequest;
import com.allergyllm.platform.medication.dto.MedicationPlanView;
import com.allergyllm.platform.medication.dto.PlanLogRequest;
import com.allergyllm.platform.medication.dto.PlanLogView;
import com.allergyllm.platform.medication.dto.ReminderIcsView;
import com.allergyllm.platform.medication.dto.ReminderPreferenceRequest;
import com.allergyllm.platform.medication.dto.ReminderSlotView;
import com.allergyllm.platform.medication.dto.TodayView;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/profiles/{profileId}/medication-plans")
public class MedicationPlanController {

    private final MedicationPlanService planService;

    public MedicationPlanController(MedicationPlanService planService) {
        this.planService = planService;
    }

    @Operation(summary = "未来 N 天的用药提醒点（Web 系统通知 / 安卓本地通知共用）")
    @GetMapping("/reminder-schedule")
    public ApiResponse<List<ReminderSlotView>> reminderSchedule(
            @PathVariable Long profileId,
            @RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(planService.reminderSchedule(
                SecurityUtils.currentUser().userId(), profileId, days));
    }

    @Operation(summary = "更新用药计划的提醒偏好（应用内提醒开关 / 是否已设手机闹钟）")
    @PutMapping("/{planId}/reminder-preference")
    public ApiResponse<MedicationPlanView> updateReminderPreference(
            @PathVariable Long profileId, @PathVariable Long planId,
            @RequestBody ReminderPreferenceRequest request) {
        return ApiResponse.ok(planService.updateReminderPreference(
                SecurityUtils.currentUser().userId(), profileId, planId, request));
    }

    @Operation(summary = "查询档案的用药计划列表")
    @GetMapping
    public ApiResponse<PageView<MedicationPlanView>> list(
            @PathVariable Long profileId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(planService.list(
                SecurityUtils.currentUser().userId(), profileId, status, page, size));
    }

    @Operation(summary = "新增用药计划")
    @PostMapping
    public ApiResponse<MedicationPlanView> create(@PathVariable Long profileId,
                                                  @Valid @RequestBody MedicationPlanRequest request) {
        return ApiResponse.ok(planService.create(
                SecurityUtils.currentUser().userId(), profileId, request));
    }

    @Operation(summary = "编辑用药计划")
    @PutMapping("/{planId}")
    public ApiResponse<MedicationPlanView> update(@PathVariable Long profileId,
                                                  @PathVariable Long planId,
                                                  @Valid @RequestBody MedicationPlanRequest request) {
        return ApiResponse.ok(planService.update(
                SecurityUtils.currentUser().userId(), profileId, planId, request));
    }

    @Operation(summary = "停用/恢复/完成用药计划")
    @PutMapping("/{planId}/status")
    public ApiResponse<MedicationPlanView> updateStatus(@PathVariable Long profileId,
                                                        @PathVariable Long planId,
                                                        @RequestBody PlanStatusRequest request) {
        return ApiResponse.ok(planService.updateStatus(
                SecurityUtils.currentUser().userId(), profileId, planId, request.planStatus()));
    }

    @Operation(summary = "删除用药计划（同时删除打卡日志）")
    @DeleteMapping("/{planId}")
    public ApiResponse<Void> delete(@PathVariable Long profileId, @PathVariable Long planId) {
        planService.delete(SecurityUtils.currentUser().userId(), profileId, planId);
        return ApiResponse.ok();
    }

    @Operation(summary = "指定日期的用药待办清单")
    @GetMapping("/today")
    public ApiResponse<TodayView> today(
            @PathVariable Long profileId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(planService.today(
                SecurityUtils.currentUser().userId(), profileId, date));
    }

    @Operation(summary = "记录某个时间点的用药打卡（已服用/已跳过）")
    @PostMapping("/{planId}/logs")
    public ApiResponse<PlanLogView> log(@PathVariable Long profileId,
                                        @PathVariable Long planId,
                                        @Valid @RequestBody PlanLogRequest request) {
        return ApiResponse.ok(planService.logDose(
                SecurityUtils.currentUser().userId(), profileId, planId, request));
    }

    @Operation(summary = "撤销某个时间点的用药打卡")
    @DeleteMapping("/{planId}/logs")
    public ApiResponse<Void> undoLog(
            @PathVariable Long profileId,
            @PathVariable Long planId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam String slotTime) {
        planService.undoLog(SecurityUtils.currentUser().userId(), profileId, planId, date, slotTime);
        return ApiResponse.ok();
    }

    @Operation(summary = "最近 N 天用药依从性统计")
    @GetMapping("/adherence")
    public ApiResponse<AdherenceView> adherence(@PathVariable Long profileId,
                                                @RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(planService.adherence(
                SecurityUtils.currentUser().userId(), profileId, days));
    }

    @Operation(summary = "导出未来 N 天用药提醒（.ics 内容，前端生成文件）")
    @GetMapping("/reminders.ics")
    public ApiResponse<ReminderIcsView> reminders(@PathVariable Long profileId,
                                                  @RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(planService.reminders(
                SecurityUtils.currentUser().userId(), profileId, days));
    }

    public record PlanStatusRequest(String planStatus) {}
}
