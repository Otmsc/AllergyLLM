package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.AgentPendingWriteMapper;
import com.allergyllm.platform.medication.MedicationService;
import com.allergyllm.platform.medication.dto.MedicationRequest;
import com.allergyllm.platform.medication.dto.ReactionRequest;
import com.allergyllm.platform.profile.ProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 待确认写入流程：工具六/七只产生 PENDING 草稿；用户明确确认后，
 * 由本服务校验归属并调用真实写入接口（MedicationService），草稿置 EXECUTED。
 */
@Service
public class PendingWriteService {

    public static final String MEDICATION = "MEDICATION";
    public static final String REACTION = "REACTION";
    public static final String PENDING = "PENDING";
    public static final String EXECUTED = "EXECUTED";
    public static final String CANCELLED = "CANCELLED";
    /** DEC-076：草稿保留 30 分钟，过期自动失效 */
    public static final long PENDING_TTL_MINUTES = 30;

    private final AgentPendingWriteMapper pendingMapper;
    private final MedicationService medicationService;
    private final ProfileService profileService;
    private final ObjectMapper objectMapper;

    public PendingWriteService(AgentPendingWriteMapper pendingMapper,
                               MedicationService medicationService,
                               ProfileService profileService, ObjectMapper objectMapper) {
        this.pendingMapper = pendingMapper;
        this.medicationService = medicationService;
        this.profileService = profileService;
        this.objectMapper = objectMapper;
    }

    /** 整理为待确认草稿；同会话旧 PENDING 草稿自动作废，避免重复写入。 */
    @Transactional
    public Long createDraft(Long userId, Long conversationId, String toolName, Object draft) {
        if (!MEDICATION.equals(toolName) && !REACTION.equals(toolName)) {
            throw new BizException(ErrorCode.VALIDATION, "不支持的待确认写入类型：" + toolName);
        }
        List<AgentPendingWrite> old = pendingMapper.selectList(
                Wrappers.<AgentPendingWrite>lambdaQuery()
                        .eq(AgentPendingWrite::getConversationId, conversationId)
                        .eq(AgentPendingWrite::getUserId, userId)
                        .eq(AgentPendingWrite::getStatus, PENDING));
        for (AgentPendingWrite row : old) {
            row.setStatus(CANCELLED);
            pendingMapper.updateById(row);
        }
        AgentPendingWrite row = new AgentPendingWrite();
        row.setConversationId(conversationId);
        row.setUserId(userId);
        row.setToolName(toolName);
        row.setDraftJson(writeJson(draft));
        row.setStatus(PENDING);
        row.setCreatedAt(LocalDateTime.now());
        pendingMapper.insert(row);
        return row.getPendingId();
    }

    /** 取当前会话最新一条 PENDING 草稿（DEC-076：30 分钟 TTL，过期视为不存在）；不存在返回 null。 */
    public AgentPendingWrite latestPending(Long userId, Long conversationId) {
        List<AgentPendingWrite> rows = pendingMapper.selectList(
                Wrappers.<AgentPendingWrite>lambdaQuery()
                        .eq(AgentPendingWrite::getConversationId, conversationId)
                        .eq(AgentPendingWrite::getUserId, userId)
                        .eq(AgentPendingWrite::getStatus, PENDING)
                        .ge(AgentPendingWrite::getCreatedAt, LocalDateTime.now().minusMinutes(PENDING_TTL_MINUTES))
                        .orderByDesc(AgentPendingWrite::getPendingId)
                        .last("LIMIT 1"));
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** DEC-076：用户显式取消（取消/不记录/别写入…）时作废草稿。 */
    @Transactional
    public void cancelPending(Long userId, Long conversationId) {
        pendingMapper.update(null, Wrappers.<AgentPendingWrite>lambdaUpdate()
                .eq(AgentPendingWrite::getConversationId, conversationId)
                .eq(AgentPendingWrite::getUserId, userId)
                .eq(AgentPendingWrite::getStatus, PENDING)
                .set(AgentPendingWrite::getStatus, CANCELLED));
    }

    /** 用户确认后执行真实写入；无 PENDING 草稿时直接拒绝。DEC-076：先 CAS 认领再写业务，防并发双写。 */
    @Transactional
    public ExecutedWrite executePending(Long userId, Long conversationId) {
        AgentPendingWrite pending = latestPending(userId, conversationId);
        if (pending == null) {
            throw new BizException(ErrorCode.VALIDATION,
                    "当前没有待确认的写入草稿（或已过期/已取消），请先描述要记录的用药或过敏反应信息");
        }
        int claimed = pendingMapper.update(null, Wrappers.<AgentPendingWrite>lambdaUpdate()
                .eq(AgentPendingWrite::getPendingId, pending.getPendingId())
                .eq(AgentPendingWrite::getStatus, PENDING)
                .set(AgentPendingWrite::getStatus, EXECUTED)
                .set(AgentPendingWrite::getExecutedAt, LocalDateTime.now()));
        if (claimed == 0) {
            throw new BizException(ErrorCode.VALIDATION, "该草稿已被处理（并发或重复确认），未重复写入");
        }
        Object written;
        if (MEDICATION.equals(pending.getToolName())) {
            MedicationDraft draft = readJson(pending.getDraftJson(), MedicationDraft.class);
            written = medicationService.createMedication(userId, draft.profileId(),
                    new MedicationRequest(draft.drugId(), draft.drugName(), draft.doseDesc(),
                            draft.frequencyDesc(), parseDate(draft.startDate()), parseDate(draft.endDate()),
                            draft.medicationStatus(), draft.note()));
        } else {
            ReactionDraft draft = readJson(pending.getDraftJson(), ReactionDraft.class);
            written = medicationService.createReaction(userId, draft.profileId(),
                    new ReactionRequest(draft.medicationId(), draft.drugName(),
                            parseDateTime(draft.occurredAt()), draft.symptomDesc(), draft.severityCode(),
                            draft.outcomeDesc(), draft.reportSource(), draft.note()));
        }
        return new ExecutedWrite(pending.getToolName(), pending.getPendingId(), written);
    }

    /** 校验草稿中的档案归属（创建草稿时调用，越权直接 404/403）。 */
    public void requireProfileAccess(Long userId, Long profileId) {
        profileService.get(userId, profileId);
    }

    public record MedicationDraft(Long profileId, Long drugId, String drugName, String doseDesc,
                                  String frequencyDesc, String startDate, String endDate,
                                  String medicationStatus, String note) {
    }

    public record ReactionDraft(Long profileId, Long medicationId, String drugName, String occurredAt,
                                String symptomDesc, String severityCode, String outcomeDesc,
                                String reportSource, String note) {
    }

    public record ExecutedWrite(String toolName, Long pendingId, Object written) {
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return LocalDate.parse(value);
    }

    private LocalDateTime parseDateTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return LocalDateTime.parse(value);
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("草稿序列化失败", ex);
        }
    }

    private <T> T readJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.INTERNAL, "草稿内容解析失败");
        }
    }
}
