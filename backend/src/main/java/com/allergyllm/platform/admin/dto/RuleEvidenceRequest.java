package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 规则证据字段维护：证据等级 / 原文摘录 / 定位（DEC-103）。 */
public record RuleEvidenceRequest(
        @Pattern(regexp = "^$|^[ABCD]$", message = "evidenceLevel 只能是 A、B、C、D 或留空")
        String evidenceLevel,
        @Size(max = 1000, message = "证据原文摘录不能超过 1000 字") String evidenceQuote,
        @Size(max = 300, message = "原文定位不能超过 300 字") String evidenceLocator) {
}
