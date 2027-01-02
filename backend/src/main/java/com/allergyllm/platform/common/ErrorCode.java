package com.allergyllm.platform.common;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    VALIDATION(40001, HttpStatus.BAD_REQUEST, "请求参数不合法"),
    UNAUTHORIZED(40101, HttpStatus.UNAUTHORIZED, "未登录或登录已失效"),
    FORBIDDEN(40301, HttpStatus.FORBIDDEN, "无权访问该资源"),
    CONSENT_REQUIRED(40302, HttpStatus.FORBIDDEN, "需先完成敏感个人信息处理同意"),
    NOT_FOUND(40401, HttpStatus.NOT_FOUND, "资源不存在"),
    CONFLICT(40901, HttpStatus.CONFLICT, "数据冲突"),
    TOO_MANY_REQUESTS(42901, HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁"),
    INTERNAL(50001, HttpStatus.INTERNAL_SERVER_ERROR, "系统内部错误");

    private final int code;
    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(int code, HttpStatus status, String defaultMessage) {
        this.code = code;
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public int code() {
        return code;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
