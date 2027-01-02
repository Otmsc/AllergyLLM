package com.allergyllm.platform.kg.importer;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;

import java.util.Locale;

public enum ImportType {
    GRAPH,
    INSTRUCTION;

    public static ImportType from(String value) {
        if (value == null || value.isBlank()) {
            throw new BizException(ErrorCode.VALIDATION, "请指定导入类型：GRAPH 或 INSTRUCTION");
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.VALIDATION, "不支持的导入类型：" + value);
        }
    }
}
