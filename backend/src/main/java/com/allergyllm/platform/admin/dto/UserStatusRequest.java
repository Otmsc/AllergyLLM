package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UserStatusRequest(
        @NotNull(message = "accountStatus 不能为空")
        @Min(value = 0, message = "accountStatus 只能为 0 或 1")
        @Max(value = 1, message = "accountStatus 只能为 0 或 1")
        Integer accountStatus) {
}
