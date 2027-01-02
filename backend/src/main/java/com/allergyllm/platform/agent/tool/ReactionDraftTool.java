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
 * 工具七：过敏反应记录整理。将用户描述整理为结构化待确认内容，
 * 只有用户明确确认后才调用真实写入接口。
 */
@Component
public class ReactionDraftTool implements AgentTool {

    public static final String NAME = "REACTION_DRAFT";

    private final AgentSupport support;
    private final PendingWriteService pendingWriteService;

    public ReactionDraftTool(AgentSupport support, PendingWriteService pendingWriteService) {
        this.support = support;
        this.pendingWriteService = pendingWriteService;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "将用户描述的过敏反应整理为结构化待确认记录（需用户明确确认后才写入）";
    }

    @Override
    public List<ToolParamSpec> paramSchema() {
        return List.of(
                ToolParamSpec.optionalLong("profileId"),
                ToolParamSpec.optionalLong("medicationId"),
                ToolParamSpec.optionalString("drugName", 100),
                ToolParamSpec.optionalString("occurredAt", 40),
                ToolParamSpec.requiredString("symptomDesc", 500),
                ToolParamSpec.optionalEnum("severityCode", 20, "LOW", "MEDIUM", "HIGH", "UNKNOWN"),
                ToolParamSpec.optionalString("outcomeDesc", 500),
                ToolParamSpec.optionalEnum("reportSource", 30, "SELF_REPORTED", "CLINICAL_RECORD", "OTHER"),
                ToolParamSpec.optionalString("note", 500));
    }

    @Override
    public ToolResult execute(ToolRequest request, ToolContext context) {
        ProfileView profile = support.resolveProfile(context.user(), request.longValue("profileId"));
        if (profile == null) {
            return ToolResult.fail(name(), "当前用户没有可用的过敏档案，请先创建档案");
        }
        String symptomDesc = request.string("symptomDesc");
        if (symptomDesc == null || symptomDesc.isBlank()) {
            return ToolResult.fail(name(), "缺少症状描述，请说明出现的过敏反应表现");
        }
        PendingWriteService.ReactionDraft draft = new PendingWriteService.ReactionDraft(
                profile.profileId(), request.longValue("medicationId"),
                request.string("drugName"), request.string("occurredAt"),
                symptomDesc, request.string("severityCode"),
                request.string("outcomeDesc"), request.string("reportSource"),
                request.string("note"));
        Long pendingId = pendingWriteService.createDraft(context.user().userId(),
                context.conversationId(), PendingWriteService.REACTION, draft);
        Map<String, Object> data = ToolResult.dataMap();
        data.put("pendingId", pendingId);
        data.put("profileId", profile.profileId());
        data.put("symptomDesc", symptomDesc);
        data.put("severityCode", request.string("severityCode"));
        data.put("occurredAt", request.string("occurredAt"));
        data.put("status", PendingWriteService.PENDING);
        data.put("confirmRequired", true);
        data.put("message", "已整理为待确认过敏反应记录：症状「" + symptomDesc + "」。"
                + (request.string("severityCode") == null ? "" : "严重度：" + request.string("severityCode") + "；")
                + (request.string("occurredAt") == null ? "" : "发生时间：" + request.string("occurredAt") + "；")
                + "请核对以上内容；整句回复「确认」才会写入档案；回复「取消/不记录」放弃；草稿保留 30 分钟。");
        return ToolResult.ok(name(), data);
    }
}
