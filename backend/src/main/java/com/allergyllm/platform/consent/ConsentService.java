package com.allergyllm.platform.consent;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.UserConsentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 服务端敏感个人信息处理同意（DEC-076，评审 P0-4 修复）。
 * 同意记录落库、版本化、可撤回；健康数据写操作强校验数据主体同意。
 */
@Service
public class ConsentService {

    public static final String PURPOSE = "SENSITIVE_HEALTH";
    public static final String CURRENT_VERSION = "v2.0";

    private final UserConsentMapper consentMapper;

    public ConsentService(UserConsentMapper consentMapper) {
        this.consentMapper = consentMapper;
    }

    public ConsentView status(Long userId) {
        UserConsent active = activeConsent(userId);
        if (active == null) {
            return new ConsentView(false, null, null, null);
        }
        return new ConsentView(true, active.getConsentVersion(), active.getAgreedAt(), null);
    }

    @Transactional
    public ConsentView agree(Long userId) {
        UserConsent row = new UserConsent();
        row.setUserId(userId);
        row.setConsentVersion(CURRENT_VERSION);
        row.setPurposeCode(PURPOSE);
        row.setAgreedAt(LocalDateTime.now());
        consentMapper.insert(row);
        return new ConsentView(true, row.getConsentVersion(), row.getAgreedAt(), null);
    }

    @Transactional
    public ConsentView withdraw(Long userId) {
        LocalDateTime now = LocalDateTime.now();
        consentMapper.update(null, Wrappers.<UserConsent>lambdaUpdate()
                .eq(UserConsent::getUserId, userId)
                .eq(UserConsent::getPurposeCode, PURPOSE)
                .isNull(UserConsent::getWithdrawnAt)
                .set(UserConsent::getWithdrawnAt, now));
        return new ConsentView(false, null, null, now);
    }

    /** 健康数据写操作前置校验：数据主体未同意或已撤回时拒绝（40302）。 */
    public void requireConsent(Long userId) {
        if (activeConsent(userId) == null) {
            throw new BizException(ErrorCode.CONSENT_REQUIRED,
                    "需先完成敏感个人信息处理同意后方可记录健康数据");
        }
    }

    private UserConsent activeConsent(Long userId) {
        List<UserConsent> rows = consentMapper.selectList(Wrappers.<UserConsent>lambdaQuery()
                .eq(UserConsent::getUserId, userId)
                .eq(UserConsent::getPurposeCode, PURPOSE)
                .isNull(UserConsent::getWithdrawnAt)
                .orderByDesc(UserConsent::getConsentId)
                .last("LIMIT 1"));
        return rows.isEmpty() ? null : rows.get(0);
    }

    public record ConsentView(boolean agreed, String version, LocalDateTime agreedAt, LocalDateTime withdrawnAt) {
    }
}