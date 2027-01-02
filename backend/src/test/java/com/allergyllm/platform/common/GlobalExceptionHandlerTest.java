package com.allergyllm.platform.common;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingServletRequestParameterException;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 验证请求参数类型不匹配（如日期格式错误）时返回 400，而不是 500。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void typeMismatchShouldReturnBadRequest() {
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "not-a-date", LocalDate.class, "fromDate", (MethodParameter) null, null);

        ResponseEntity<ApiResponse<Void>> response = handler.handleTypeMismatch(ex);

        assertEquals(400, response.getStatusCode().value());
        assertEquals(ErrorCode.VALIDATION.code(), response.getBody().code());
        assertEquals("fromDate 参数格式不正确", response.getBody().message());
    }

    /** 阶段七回归：缺少必填请求参数（如审计接口 conversationId）应返回 400 而非 500。 */
    @Test
    void missingRequiredParamShouldReturnBadRequest() {
        MissingServletRequestParameterException ex =
                new MissingServletRequestParameterException("conversationId", "Long");

        ResponseEntity<ApiResponse<Void>> response = handler.handleMissingParam(ex);

        assertEquals(400, response.getStatusCode().value());
        assertEquals(ErrorCode.VALIDATION.code(), response.getBody().code());
        assertEquals("conversationId 参数不能为空", response.getBody().message());
    }

    @Test
    void methodNotSupportedShouldReturn405Not500() {
        // DEC-109：用 GET 探测只支持 POST 的接口应返回 405（避免启动探测被误判为后端 500）
        org.springframework.web.HttpRequestMethodNotSupportedException ex =
                new org.springframework.web.HttpRequestMethodNotSupportedException("GET");

        ResponseEntity<ApiResponse<Void>> response = handler.handleMethodNotSupported(ex);

        assertEquals(405, response.getStatusCode().value());
        assertEquals(40500, response.getBody().code());
        assertEquals("请求方法不支持", response.getBody().message());
    }

    @Test
    void noResourceShouldReturnNotFound() {
        // DEC-078：已下线/未知路径（NoResourceFoundException）应 404 而非 catch-all 500
        org.springframework.web.servlet.resource.NoResourceFoundException ex =
                new org.springframework.web.servlet.resource.NoResourceFoundException(
                        org.springframework.http.HttpMethod.GET, "api/assistant/status");

        ResponseEntity<ApiResponse<Void>> response = handler.handleNoResource(ex);

        assertEquals(404, response.getStatusCode().value());
        assertEquals(ErrorCode.NOT_FOUND.code(), response.getBody().code());
    }
}
