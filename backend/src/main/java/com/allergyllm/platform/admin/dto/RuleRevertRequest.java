package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 规则回滚请求：基于某条审计快照恢复规则内容，恢复后一律回到 PENDING 待重新审核。
 */
public record RuleRevertRequest(
        @NotNull Long auditId,
        Boolean useBefore,
        @Size(max = 500) String changeReason) {
}
