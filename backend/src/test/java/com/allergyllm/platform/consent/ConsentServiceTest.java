package com.allergyllm.platform.consent;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.UserConsentMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 服务端同意（DEC-076）：落库、撤回、健康写操作强校验。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ConsentServiceTest {

    @Mock
    private UserConsentMapper consentMapper;

    private ConsentService service;

    @org.junit.jupiter.api.BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration configuration =
                new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant assistant =
                new org.apache.ibatis.builder.MapperBuilderAssistant(configuration, "consent-test");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, UserConsent.class);
    }

    @BeforeEach
    void setUp() {
        service = new ConsentService(consentMapper);
        when(consentMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    void requireConsentWithoutRecordShouldReject40302() {
        assertThatThrownBy(() -> service.requireConsent(2L))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONSENT_REQUIRED);
    }

    @Test
    void agreeShouldPersistVersionedRecord() {
        ConsentService.ConsentView view = service.agree(2L);
        verify(consentMapper).insert(any(UserConsent.class));
        assertThat(view.agreed()).isTrue();
        assertThat(view.version()).isEqualTo(ConsentService.CURRENT_VERSION);
    }

    @Test
    void activeConsentShouldPassRequirement() {
        UserConsent active = new UserConsent();
        active.setConsentId(1L);
        active.setUserId(2L);
        active.setConsentVersion("v2.0");
        active.setAgreedAt(LocalDateTime.now());
        when(consentMapper.selectList(any())).thenReturn(List.of(active));

        service.requireConsent(2L);
        assertThat(service.status(2L).agreed()).isTrue();
    }

    @Test
    void withdrawShouldMarkWithdrawnAndBlockWrites() {
        ConsentService.ConsentView view = service.withdraw(2L);
        verify(consentMapper).update(any(), any());
        assertThat(view.agreed()).isFalse();
        assertThat(view.withdrawnAt()).isNotNull();
        assertThatThrownBy(() -> service.requireConsent(2L))
                .isInstanceOf(BizException.class);
    }
}