package com.example.interview.room;

import java.util.Map;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    final HttpStatus status;
    final String code;
    final Map<String, String> fieldErrors;
    final Object current;
    ApiException(HttpStatus status, String code, String message) { this(status, code, message, null, null); }
    ApiException(HttpStatus status, String code, String message, Map<String, String> fields, Object current) {
        super(message); this.status = status; this.code = code; this.fieldErrors = fields; this.current = current;
    }
    static ApiException notFound() { return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "요청한 항목을 찾을 수 없습니다."); }
    static ApiException unauthorized() { return new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "로그인이 필요합니다."); }
    static ApiException invalid(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, Map.of(field, message), null);
    }
    static ApiException conflict(Object current) {
        return new ApiException(HttpStatus.CONFLICT, "VERSION_CONFLICT", "다른 화면에서 변경되었습니다. 최신 내용을 확인해 주세요.", null, current);
    }
}
