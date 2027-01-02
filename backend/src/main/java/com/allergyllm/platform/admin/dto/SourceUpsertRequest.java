package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record SourceUpsertRequest(
        @NotBlank(message = "来源名称不能为空")
        @Size(max = 150, message = "来源名称不能超过 150 字")
        String sourceName,
        @NotBlank(message = "来源类型不能为空")
        String sourceType,
        @Size(max = 150, message = "发布机构不能超过 150 字") String publisher,
        @Size(max = 500, message = "来源地址不能超过 500 字") String sourceUrl,
        @Size(max = 200, message = "文件标题不能超过 200 字") String documentTitle,
        @Size(max = 80, message = "文件编号不能超过 80 字") String documentNo,
        LocalDate publishedDate,
        LocalDate revisionDate,
        @Size(max = 500, message = "授权说明不能超过 500 字") String licenseNote,
        Integer sourceStatus) {
}
