package com.allergyllm.platform.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.AgentPendingWriteMapper;
import com.allergyllm.platform.medication.MedicationService;
import com.allergyllm.platform.medication.dto.MedicationRequest;
import com.allergyllm.platform.medication.dto.ReactionRequest;
import com.allergyllm.platform.profile.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 待确认写入流程测试：草稿 → 明确确认 → 真实写入；未确认绝不写入。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PendingWriteServiceTest {

    @Mock
    private AgentPendingWriteMapper pendingMapper;
    @Mock
    private MedicationService medicationService;
    @Mock
    private ProfileService profileService;

    private PendingWriteService service;

    @org.junit.jupiter.api.BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration configuration =
                new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant assistant =
                new org.apache.ibatis.builder.MapperBuilderAssistant(configuration, "pending-write-test");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, AgentPendingWrite.class);
    }

    @BeforeEach
    void setUp() {
        service = new PendingWriteService(pendingMapper, medicationService, profileService,
                new ObjectMapper());
        when(pendingMapper.selectList(any())).thenReturn(List.of());
        // DEC-076：CAS 认领条件更新默认成功
        when(pendingMapper.update(any(), any())).thenReturn(1);
    }

    @Test
    void createDraftCancelsOldPending() {
        AgentPendingWrite old = new AgentPendingWrite();
        old.setPendingId(1L);
        old.setStatus(PendingWriteService.PENDING);
        when(pendingMapper.selectList(any())).thenReturn(List.of(old));

        service.createDraft(2L, 1L, PendingWriteService.MEDICATION,
                new PendingWriteService.MedicationDraft(7L, 1L, "阿莫西林胶囊",
                        null, null, null, null, "CURRENT", null));

        verify(pendingMapper).updateById(old);
        assertThat(old.getStatus()).isEqualTo(PendingWriteService.CANCELLED);
        ArgumentCaptor<AgentPendingWrite> captor = ArgumentCaptor.forClass(AgentPendingWrite.class);
        verify(pendingMapper).insert(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(PendingWriteService.PENDING);
        assertThat(captor.getValue().getToolName()).isEqualTo(PendingWriteService.MEDICATION);
        assertThat(captor.getValue().getUserId()).isEqualTo(2L);
    }

    @Test
    void executeWithoutDraftIsRefused() {
        when(pendingMapper.selectList(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.executePending(2L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("没有待确认的写入草稿");
        verify(medicationService, never()).createMedication(anyLong(), anyLong(), any());
        verify(medicationService, never()).createReaction(anyLong(), anyLong(), any());
    }

    @Test
    void confirmMedicationExecutesRealWrite() {
        AgentPendingWrite pending = draft(PendingWriteService.MEDICATION,
                "{\"profileId\":7,\"drugId\":1,\"drugName\":\"阿莫西林胶囊\",\"doseDesc\":null,"
                        + "\"frequencyDesc\":\"每日两次\",\"startDate\":\"2026-12-01\",\"endDate\":null,"
                        + "\"medicationStatus\":\"CURRENT\",\"note\":null}");
        when(pendingMapper.selectList(any())).thenReturn(List.of(pending));

        PendingWriteService.ExecutedWrite executed = service.executePending(2L, 1L);

        assertThat(executed.toolName()).isEqualTo(PendingWriteService.MEDICATION);
        ArgumentCaptor<MedicationRequest> captor = ArgumentCaptor.forClass(MedicationRequest.class);
        verify(medicationService).createMedication(eq(2L), eq(7L), captor.capture());
        assertThat(captor.getValue().drugName()).isEqualTo("阿莫西林胶囊");
        assertThat(captor.getValue().frequencyDesc()).isEqualTo("每日两次");
        assertThat(captor.getValue().startDate().toString()).isEqualTo("2026-12-01");
        // DEC-076：状态经 CAS 条件更新落库（不再 updateById 整行）
        verify(pendingMapper).update(any(), any());
    }

    @Test
    void confirmReactionExecutesRealWrite() {
        AgentPendingWrite pending = draft(PendingWriteService.REACTION,
                "{\"profileId\":7,\"medicationId\":null,\"drugName\":\"阿莫西林胶囊\",\"occurredAt\":null,"
                        + "\"symptomDesc\":\"全身起皮疹\",\"severityCode\":\"MEDIUM\",\"outcomeDesc\":null,"
                        + "\"reportSource\":\"USER\",\"note\":null}");
        when(pendingMapper.selectList(any())).thenReturn(List.of(pending));

        PendingWriteService.ExecutedWrite executed = service.executePending(2L, 1L);

        assertThat(executed.toolName()).isEqualTo(PendingWriteService.REACTION);
        ArgumentCaptor<ReactionRequest> captor = ArgumentCaptor.forClass(ReactionRequest.class);
        verify(medicationService).createReaction(eq(2L), eq(7L), captor.capture());
        assertThat(captor.getValue().symptomDesc()).isEqualTo("全身起皮疹");
        assertThat(captor.getValue().severityCode()).isEqualTo("MEDIUM");
    }

    @Test
    void casConflictMustNotDoubleWrite() {
        // DEC-076 并发回归：认领失败（已被其他请求执行）时绝不写业务表
        AgentPendingWrite pending = draft(PendingWriteService.MEDICATION,
                "{\"profileId\":7,\"drugId\":1,\"drugName\":\"阿莫西林胶囊\",\"doseDesc\":null,"
                        + "\"frequencyDesc\":null,\"startDate\":null,\"endDate\":null,"
                        + "\"medicationStatus\":\"CURRENT\",\"note\":null}");
        when(pendingMapper.selectList(any())).thenReturn(List.of(pending));
        when(pendingMapper.update(any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.executePending(2L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已被处理");
        verify(medicationService, never()).createMedication(anyLong(), anyLong(), any());
    }

    @Test
    void cancelPendingMarksCancelled() {
        service.cancelPending(2L, 1L);
        verify(pendingMapper).update(any(), any());
    }

    @Test
    void writeToOthersProfileFailsAndDraftStaysPending() {
        AgentPendingWrite pending = draft(PendingWriteService.MEDICATION,
                "{\"profileId\":99,\"drugId\":1,\"drugName\":\"阿莫西林胶囊\",\"doseDesc\":null,"
                        + "\"frequencyDesc\":null,\"startDate\":null,\"endDate\":null,"
                        + "\"medicationStatus\":\"CURRENT\",\"note\":null}");
        when(pendingMapper.selectList(any())).thenReturn(List.of(pending));
        when(medicationService.createMedication(eq(2L), eq(99L), any()))
                .thenThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问该资源"));

        assertThatThrownBy(() -> service.executePending(2L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无权访问该资源");
        assertThat(pending.getStatus()).isEqualTo(PendingWriteService.PENDING);
    }

    @Test
    void latestPendingReturnsNewestOnly() {
        when(pendingMapper.selectList(any())).thenReturn(List.of());

        AgentPendingWrite latest = service.latestPending(2L, 1L);
        assertThat(latest).isNull();
        verify(pendingMapper, times(1)).selectList(any());
    }

    private AgentPendingWrite draft(String toolName, String json) {
        AgentPendingWrite pending = new AgentPendingWrite();
        pending.setPendingId(1L);
        pending.setConversationId(1L);
        pending.setUserId(2L);
        pending.setToolName(toolName);
        pending.setDraftJson(json);
        pending.setStatus(PendingWriteService.PENDING);
        return pending;
    }
}
