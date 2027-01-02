package com.allergyllm.platform.user;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.agent.AgentPendingWrite;
import com.allergyllm.platform.ai.AiAdviceRecord;
import com.allergyllm.platform.consent.UserConsent;
import com.allergyllm.platform.conversation.AiConversation;
import com.allergyllm.platform.conversation.AiConversationMessage;
import com.allergyllm.platform.family.FamilyInvitation;
import com.allergyllm.platform.mapper.AdverseReactionMapper;
import com.allergyllm.platform.mapper.AgentPendingWriteMapper;
import com.allergyllm.platform.mapper.AiAdviceRecordMapper;
import com.allergyllm.platform.mapper.AiConversationMapper;
import com.allergyllm.platform.mapper.AiConversationMessageMapper;
import com.allergyllm.platform.mapper.AiLlmUsageMapper;
import com.allergyllm.platform.mapper.AiToolCallLogMapper;
import com.allergyllm.platform.mapper.AiWebSearchUsageMapper;
import com.allergyllm.platform.mapper.FamilyInvitationMapper;
import com.allergyllm.platform.mapper.MedicationRecordMapper;
import com.allergyllm.platform.mapper.ProfileAccessMapper;
import com.allergyllm.platform.mapper.ProfileAllergyMapper;
import com.allergyllm.platform.mapper.ScreeningDetailMapper;
import com.allergyllm.platform.mapper.ScreeningRecordMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.mapper.UserConsentMapper;
import com.allergyllm.platform.mapper.UserProfileMapper;
import com.allergyllm.platform.medication.AdverseReaction;
import com.allergyllm.platform.medication.MedicationRecord;
import com.allergyllm.platform.profile.ProfileAccess;
import com.allergyllm.platform.profile.ProfileAllergy;
import com.allergyllm.platform.profile.UserProfile;
import com.allergyllm.platform.screening.ScreeningDetail;
import com.allergyllm.platform.screening.ScreeningRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 个人数据导出与账号注销（DEC-076，评审 P0-4 修复）。
 * 注销：立即删除健康数据与 AI 会话/审计数据，账号匿名化（保留匿名主键供审计外键完整）。
 */
@Service
public class UserDataService {

    private final UserProfileMapper profileMapper;
    private final ProfileAllergyMapper allergyMapper;
    private final ProfileAccessMapper accessMapper;
    private final MedicationRecordMapper medicationMapper;
    private final AdverseReactionMapper reactionMapper;
    private final ScreeningRecordMapper screeningMapper;
    private final ScreeningDetailMapper detailMapper;
    private final AiAdviceRecordMapper adviceMapper;
    private final AiConversationMapper conversationMapper;
    private final AiConversationMessageMapper messageMapper;
    private final AiToolCallLogMapper toolLogMapper;
    private final AiLlmUsageMapper usageMapper;
    private final AgentPendingWriteMapper pendingMapper;
    private final AiWebSearchUsageMapper webSearchMapper;
    private final FamilyInvitationMapper invitationMapper;
    private final UserConsentMapper consentMapper;
    private final SysUserMapper userMapper;

    public UserDataService(UserProfileMapper profileMapper, ProfileAllergyMapper allergyMapper,
                           ProfileAccessMapper accessMapper, MedicationRecordMapper medicationMapper,
                           AdverseReactionMapper reactionMapper, ScreeningRecordMapper screeningMapper,
                           ScreeningDetailMapper detailMapper, AiAdviceRecordMapper adviceMapper,
                           AiConversationMapper conversationMapper, AiConversationMessageMapper messageMapper,
                           AiToolCallLogMapper toolLogMapper, AiLlmUsageMapper usageMapper,
                           AgentPendingWriteMapper pendingMapper, AiWebSearchUsageMapper webSearchMapper,
                           FamilyInvitationMapper invitationMapper, UserConsentMapper consentMapper,
                           SysUserMapper userMapper) {
        this.profileMapper = profileMapper;
        this.allergyMapper = allergyMapper;
        this.accessMapper = accessMapper;
        this.medicationMapper = medicationMapper;
        this.reactionMapper = reactionMapper;
        this.screeningMapper = screeningMapper;
        this.detailMapper = detailMapper;
        this.adviceMapper = adviceMapper;
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.toolLogMapper = toolLogMapper;
        this.usageMapper = usageMapper;
        this.pendingMapper = pendingMapper;
        this.webSearchMapper = webSearchMapper;
        this.invitationMapper = invitationMapper;
        this.consentMapper = consentMapper;
        this.userMapper = userMapper;
    }

    /** 导出本人全部健康数据与同意记录（数据可携带权）。 */
    public Map<String, Object> export(Long userId) {
        List<Long> profileIds = profileIdsOf(userId);
        List<Long> screeningIds = screeningIdsOf(profileIds);
        List<Long> conversationIds = conversationIdsOf(userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("exportedAt", LocalDateTime.now().toString());
        out.put("profiles", profileMapper.selectList(Wrappers.<UserProfile>lambdaQuery()
                .eq(UserProfile::getOwnerUserId, userId)));
        out.put("allergies", profileIds.isEmpty() ? List.of() : allergyMapper.selectList(
                Wrappers.<ProfileAllergy>lambdaQuery().in(ProfileAllergy::getProfileId, profileIds)));
        out.put("medications", profileIds.isEmpty() ? List.of() : medicationMapper.selectList(
                Wrappers.<MedicationRecord>lambdaQuery().in(MedicationRecord::getProfileId, profileIds)));
        out.put("reactions", profileIds.isEmpty() ? List.of() : reactionMapper.selectList(
                Wrappers.<AdverseReaction>lambdaQuery().in(AdverseReaction::getProfileId, profileIds)));
        out.put("screenings", profileIds.isEmpty() ? List.of() : screeningMapper.selectList(
                Wrappers.<ScreeningRecord>lambdaQuery().in(ScreeningRecord::getProfileId, profileIds)));
        out.put("screeningDetails", screeningIds.isEmpty() ? List.of() : detailMapper.selectList(
                Wrappers.<ScreeningDetail>lambdaQuery().in(ScreeningDetail::getScreeningId, screeningIds)));
        out.put("consents", consentMapper.selectList(Wrappers.<UserConsent>lambdaQuery()
                .eq(UserConsent::getUserId, userId)));
        out.put("conversations", conversationMapper.selectList(Wrappers.<AiConversation>lambdaQuery()
                .eq(AiConversation::getUserId, userId)));
        out.put("conversationMessages", conversationIds.isEmpty() ? List.of() : messageMapper.selectList(
                Wrappers.<AiConversationMessage>lambdaQuery()
                        .in(AiConversationMessage::getConversationId, conversationIds)));
        return out;
    }

    /** 注销：删除健康数据与 AI 数据，账号匿名化、停用。 */
    @Transactional
    public void deleteAccount(Long userId) {
        List<Long> profileIds = profileIdsOf(userId);
        List<Long> screeningIds = screeningIdsOf(profileIds);
        List<Long> conversationIds = conversationIdsOf(userId);

        if (!conversationIds.isEmpty()) {
            messageMapper.delete(Wrappers.<AiConversationMessage>lambdaQuery()
                    .in(AiConversationMessage::getConversationId, conversationIds));
        }
        conversationMapper.delete(Wrappers.<AiConversation>lambdaQuery().eq(AiConversation::getUserId, userId));
        toolLogMapper.delete(Wrappers.<com.allergyllm.platform.agent.AiToolCallLog>lambdaQuery()
                .eq(com.allergyllm.platform.agent.AiToolCallLog::getUserId, userId));
        usageMapper.delete(Wrappers.<com.allergyllm.platform.llm.AiLlmUsage>lambdaQuery()
                .eq(com.allergyllm.platform.llm.AiLlmUsage::getUserId, userId));
        pendingMapper.delete(Wrappers.<AgentPendingWrite>lambdaQuery().eq(AgentPendingWrite::getUserId, userId));
        webSearchMapper.delete(Wrappers.<com.allergyllm.platform.agent.websearch.AiWebSearchUsage>lambdaQuery()
                .eq(com.allergyllm.platform.agent.websearch.AiWebSearchUsage::getUserId, userId));

        if (!screeningIds.isEmpty()) {
            detailMapper.delete(Wrappers.<ScreeningDetail>lambdaQuery()
                    .in(ScreeningDetail::getScreeningId, screeningIds));
            adviceMapper.delete(Wrappers.<AiAdviceRecord>lambdaQuery()
                    .in(AiAdviceRecord::getScreeningId, screeningIds));
        }
        if (!profileIds.isEmpty()) {
            screeningMapper.delete(Wrappers.<ScreeningRecord>lambdaQuery()
                    .in(ScreeningRecord::getProfileId, profileIds));
            reactionMapper.delete(Wrappers.<AdverseReaction>lambdaQuery()
                    .in(AdverseReaction::getProfileId, profileIds));
            medicationMapper.delete(Wrappers.<MedicationRecord>lambdaQuery()
                    .in(MedicationRecord::getProfileId, profileIds));
            allergyMapper.delete(Wrappers.<ProfileAllergy>lambdaQuery()
                    .in(ProfileAllergy::getProfileId, profileIds));
            invitationMapper.delete(Wrappers.<FamilyInvitation>lambdaQuery()
                    .in(FamilyInvitation::getProfileId, profileIds));
            accessMapper.delete(Wrappers.<ProfileAccess>lambdaQuery()
                    .in(ProfileAccess::getProfileId, profileIds));
            profileMapper.delete(Wrappers.<UserProfile>lambdaQuery()
                    .in(UserProfile::getProfileId, profileIds));
        }
        // 本人作为家属被授权/本人发出的邀请残留
        accessMapper.delete(Wrappers.<ProfileAccess>lambdaQuery().eq(ProfileAccess::getUserId, userId));
        invitationMapper.delete(Wrappers.<FamilyInvitation>lambdaQuery()
                .eq(FamilyInvitation::getOwnerUserId, userId));
        consentMapper.delete(Wrappers.<UserConsent>lambdaQuery().eq(UserConsent::getUserId, userId));

        SysUser user = userMapper.selectById(userId);
        if (user != null) {
            byte[] random = new byte[24];
            new SecureRandom().nextBytes(random);
            user.setUsername("deleted_" + userId);
            user.setPasswordHash(Base64.getEncoder().encodeToString(random));
            user.setPhone(null);
            user.setAccountStatus(0);
            userMapper.updateById(user);
        }
    }

    private List<Long> profileIdsOf(Long userId) {
        return profileMapper.selectList(Wrappers.<UserProfile>lambdaQuery()
                        .eq(UserProfile::getOwnerUserId, userId))
                .stream().map(UserProfile::getProfileId).toList();
    }

    private List<Long> screeningIdsOf(List<Long> profileIds) {
        if (profileIds.isEmpty()) {
            return List.of();
        }
        return screeningMapper.selectList(Wrappers.<ScreeningRecord>lambdaQuery()
                        .in(ScreeningRecord::getProfileId, profileIds))
                .stream().map(ScreeningRecord::getScreeningId).toList();
    }

    private List<Long> conversationIdsOf(Long userId) {
        return conversationMapper.selectList(Wrappers.<AiConversation>lambdaQuery()
                        .eq(AiConversation::getUserId, userId))
                .stream().map(AiConversation::getConversationId).toList();
    }
}