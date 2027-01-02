package com.allergyllm.platform.agent.tool;

import com.allergyllm.platform.agent.AgentSupport;
import com.allergyllm.platform.agent.AgentTool;
import com.allergyllm.platform.agent.PendingWriteService;
import com.allergyllm.platform.agent.ToolParamSpec;
import com.allergyllm.platform.agent.ToolRequest;
import com.allergyllm.platform.agent.ToolResult;
import com.allergyllm.platform.profile.dto.ProfileView;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 工具六：用药记录整理。只生成待确认草稿（agent_pending_write PENDING），
 * 必须经用户明确确认后才由 PendingWriteService 调用真实写入接口。
 */
@Component
public class MedicationDraftTool implements AgentTool {

    public static final String NAME = "MEDICATION_DRAFT";

    private final AgentSupport support;
    private final PendingWriteService pendingWriteService;

    public MedicationDraftTool(AgentSupport support, PendingWriteService pendingWriteService) {
        this.support = support;
        this.pendingWriteService = pendingWriteService;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "将用户口述的用药信息整理为待确认记录（需用户明确确认后才写入）";
    }

    @Override
    public List<ToolParamSpec> paramSchema() {
        return List.of(
                ToolParamSpec.optionalLong("profileId"),
                ToolParamSpec.optionalLong("drugId"),
                ToolParamSpec.requiredString("drugName", 100),
                ToolParamSpec.optionalString("doseDesc", 200),
                ToolParamSpec.optionalString("frequencyDesc", 200),
                ToolParamSpec.optionalString("startDate", 40),
                ToolParamSpec.optionalString("endDate", 40),
                ToolParamSpec.optionalEnum("medicationStatus", 20, "CURRENT", "COMPLETED", "STOPPED"),
                ToolParamSpec.optionalString("note", 500));
    }

    @Override
    public ToolResult execute(ToolRequest request, ToolContext context) {
        ProfileView profile = support.resolveProfile(context.user(), request.longValue("profileId"));
        if (profile == null) {
            return ToolResult.fail(name(), "当前用户没有可用的过敏档案，请先创建档案");
        }
        String drugName = request.string("drugName");
        if (drugName == null || drugName.isBlank()) {
            return ToolResult.fail(name(), "缺少药品名称，请说明在服用哪种药品");
        }
        PendingWriteService.MedicationDraft draft = new PendingWriteService.MedicationDraft(
                profile.profileId(), request.longValue("drugId"), drugName,
                request.string("doseDesc"), request.string("frequencyDesc"),
                request.string("startDate"), request.string("endDate"),
                request.string("medicationStatus"), request.string("note"));
        Long pendingId = pendingWriteService.createDraft(context.user().userId(),
                context.conversationId(), PendingWriteService.MEDICATION, draft);
        Map<String, Object> data = ToolResult.dataMap();
        data.put("pendingId", pendingId);
        data.put("profileId", profile.profileId());
        data.put("drugName", drugName);
        data.put("status", PendingWriteService.PENDING);
        data.put("confirmRequired", true);
        data.put("message", "已整理为待确认用药记录：药品「" + drugName + "」。"
                + (request.string("doseDesc") == null ? "" : "剂量：" + request.string("doseDesc") + "；")
                + (request.string("frequencyDesc") == null ? "" : "频次：" + request.string("frequencyDesc") + "；")
                + (request.string("startDate") == null ? "" : "开始日期：" + request.string("startDate") + "；")
                + "请核对以上内容；整句回复「确认」才会写入档案；回复「取消/不记录」放弃；草稿保留 30 分钟。");
        return ToolResult.ok(name(), data);
    }
}
