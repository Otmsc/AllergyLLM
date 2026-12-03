package com.hnucm.allergy.common;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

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
}
