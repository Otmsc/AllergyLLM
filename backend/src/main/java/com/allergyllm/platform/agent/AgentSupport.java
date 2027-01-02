package com.allergyllm.platform.agent;

import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.query.EntityRecognizer;
import com.allergyllm.platform.security.AuthUser;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/**
 * Agent 工具公共支持：药品名称解析与默认档案选择。
 * 用户身份只来自认证上下文；档案选择只会落在当前用户可访问的档案内。
 */
@Component
public class AgentSupport {

    private final EntityRecognizer entityRecognizer;
    private final ProfileService profileService;

    public AgentSupport(EntityRecognizer entityRecognizer, ProfileService profileService) {
        this.entityRecognizer = entityRecognizer;
        this.profileService = profileService;
    }

    /** 从问题文本识别第一个 DRUG 实体；未识别返回 null。 */
    public RagViews.EntityItem findDrug(String question) {
        if (question == null || question.isBlank()) {
            return null;
        }
        return entityRecognizer.recognize(question).stream()
                .filter(entity -> "DRUG".equals(entity.type()))
                .findFirst().orElse(null);
    }

    /** 解析药品 ID：优先数字 ID，否则按名称/问题文本识别。 */
    public Long resolveDrugId(Long drugId, String drugName, String question) {
        if (drugId != null) {
            return drugId;
        }
        if (drugName != null && !drugName.isBlank()) {
            RagViews.EntityItem entity = findDrug(drugName);
            return entity == null ? null : entity.id();
        }
        RagViews.EntityItem entity = findDrug(question);
        return entity == null ? null : entity.id();
    }

    /**
     * 解析档案：显式 profileId 必须属于当前用户（由 ProfileService 校验归属）；
     * 缺省取用户默认档案，其次第一个 OWNER 档案，再其次第一个可访问档案。
     */
    public ProfileView resolveProfile(AuthUser user, Long profileId) {
        if (profileId != null) {
            return profileService.get(user.userId(), profileId);
        }
        List<ProfileView> accessible = profileService.listAccessible(user.userId());
        if (accessible.isEmpty()) {
            return null;
        }
        return accessible.stream()
                .filter(profile -> profile.isDefault() != null && profile.isDefault() == 1)
                .findFirst()
                .orElseGet(() -> accessible.stream()
                        .filter(profile -> "OWNER".equals(profile.permission()))
                        .min(Comparator.comparing(ProfileView::profileId))
                        .orElse(accessible.get(0)));
    }
}
