package com.allergyllm.platform.agent.websearch;

import com.allergyllm.platform.mapper.AiWebSearchUsageMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 外部搜索限额测试：全局/个人配额、原子扣减失败回滚、最小间隔。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WebSearchQuotaServiceTest {

    @Mock
    private AiWebSearchUsageMapper usageMapper;

    private WebSearchProperties properties;
    private WebSearchQuotaService service;

    @BeforeEach
    void setUp() {
        properties = new WebSearchProperties();
        service = new WebSearchQuotaService(usageMapper, properties);
        when(usageMapper.incrementIfBelow(anyLong(), any(LocalDate.class), anyInt())).thenReturn(1);
    }

    @Test
    void acquireSuccessDeductsGlobalAndUser() {
        assertThat(service.tryAcquire(2L)).isNull();
        verify(usageMapper).ensureRow(eq(0L), any(LocalDate.class));
        verify(usageMapper).ensureRow(eq(2L), any(LocalDate.class));
        verify(usageMapper).incrementIfBelow(eq(0L), any(LocalDate.class),
                eq(properties.getGlobalDailyLimit()));
        verify(usageMapper).incrementIfBelow(eq(2L), any(LocalDate.class),
                eq(properties.getPerUserDailyLimit()));
    }

    @Test
    void globalLimitBlocksAllUsers() {
        when(usageMapper.incrementIfBelow(eq(0L), any(LocalDate.class), anyInt())).thenReturn(0);

        assertThat(service.tryAcquire(2L)).contains("总额度");
        verify(usageMapper, never()).incrementIfBelow(eq(2L), any(LocalDate.class), anyInt());
    }

    @Test
    void userLimitRefundsGlobalCounter() {
        when(usageMapper.incrementIfBelow(eq(2L), any(LocalDate.class), anyInt())).thenReturn(0);

        assertThat(service.tryAcquire(2L)).contains("个人外部检索额度");
        verify(usageMapper).decrement(eq(0L), any(LocalDate.class));
    }

    @Test
    void minIntervalBlocksWithoutDeducting() {
        assertThat(service.tryAcquire(2L)).isNull();

        assertThat(service.tryAcquire(2L)).contains("过于频繁");
        // 第二次被间隔拦截，不扣减任何配额
        verify(usageMapper, times(1)).incrementIfBelow(eq(2L), any(LocalDate.class), anyInt());
        verify(usageMapper, times(1)).incrementIfBelow(eq(0L), any(LocalDate.class), anyInt());
    }

    @Test
    void intervalDisabledAllowsConsecutiveCalls() {
        properties.setMinIntervalMs(0);

        assertThat(service.tryAcquire(2L)).isNull();
        assertThat(service.tryAcquire(2L)).isNull();
        verify(usageMapper, times(2)).incrementIfBelow(eq(2L), any(LocalDate.class), anyInt());
    }
}
