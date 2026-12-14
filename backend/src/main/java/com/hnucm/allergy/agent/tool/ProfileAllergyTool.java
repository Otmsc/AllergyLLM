package com.hnucm.allergy.agent.tool;

import com.hnucm.allergy.agent.AgentSupport;
import com.hnucm.allergy.agent.AgentTool;
import com.hnucm.allergy.agent.ToolParamSpec;
import com.hnucm.allergy.agent.ToolRequest;
import com.hnucm.allergy.agent.ToolResult;
import com.hnucm.allergy.profile.ProfileService;
import com.hnucm.allergy.profile.dto.AllergyView;
import com.hnucm.allergy.profile.dto.ProfileView;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具二：个人过敏档案查询。用户身份只由后端认证上下文（ToolContext.user）提供；
 * 不接受任何参数指定其他用户 ID，显式 profileId 也必须属于当前用户。
 */
@Component
public class ProfileAllergyTool implements AgentTool {

    public static final String NAME = "PROFILE_ALLERGY";

    private final AgentSupport support;
    private final ProfileService profileService;

    public ProfileAllergyTool(AgentSupport support, ProfileService profileService) {
        this.support = support;
        this.profileService = profileService;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "查询当前登录用户本人可访问档案的过敏原、过敏反应记录与已确认过敏史";
    }

    @Override
    public List<ToolParamSpec> paramSchema() {
        return List.of(ToolParamSpec.optionalLong("profileId"));
    }

    @Override
    public ToolResult execute(ToolRequest request, ToolContext context) {
        Long userId = context.user().userId();
        ProfileView profile = support.resolveProfile(context.user(), request.longValue("profileId"));
        if (profile == null) {
            return ToolResult.fail(name(), "当前用户没有可用的过敏档案，请先创建档案");
        }
        List<AllergyView> allergies = profileService.listAllergies(userId, profile.profileId());
        Map<String, Object> data = ToolResult.dataMap();
        data.put("profileId", profile.profileId());
        data.put("profileName", profile.profileName());
        data.put("relationToOwner", profile.relationToOwner());
        data.put("allergies", allergies.stream().map(allergy -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("allergenName", allergy.allergenName());
            item.put("reactionDesc", allergy.reactionDesc());
            item.put("severityCode", allergy.severityCode());
            item.put("recordStatus", allergy.recordStatus());
            item.put("sourceType", allergy.sourceType());
            item.put("confirmedDate", allergy.confirmedDate() == null ? null : allergy.confirmedDate().toString());
            item.put("note", allergy.note());
            return item;
        }).toList());
        data.put("identityNote", "身份由后端认证上下文提供，未使用请求参数指定用户");
        return ToolResult.ok(name(), data);
    }
}
