package com.example.interview.room;

import java.util.LinkedHashMap;
import java.util.Map;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);
    static Map<String, Object> body(String code, String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("code", code); result.put("message", message); return result;
    }
    @ExceptionHandler(ApiException.class)
    ResponseEntity<?> api(ApiException ex) {
        Map<String, Object> value = body(ex.code, ex.getMessage());
        if (ex.fieldErrors != null) value.put("fieldErrors", ex.fieldErrors);
        if (ex.current != null) value.put("current", ex.current);
        return ResponseEntity.status(ex.status).body(value);
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> validation(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error -> fields.putIfAbsent(error.getField(), "입력 범위와 형식을 확인해 주세요."));
        Map<String, Object> value = body("VALIDATION_ERROR", "입력 내용을 확인해 주세요.");
        value.put("fieldErrors", fields);
        return ResponseEntity.badRequest().body(value);
    }
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
                       MissingServletRequestParameterException.class, ConstraintViolationException.class})
    ResponseEntity<?> malformed(Exception ex) {
        return ResponseEntity.badRequest().body(body("VALIDATION_ERROR", "요청 형식과 입력 범위를 확인해 주세요."));
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<?> integrity(DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body("DATA_CONFLICT", "같은 항목이 이미 있거나 변경된 상태입니다. 다시 확인해 주세요."));
    }
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<?> optimistic(ObjectOptimisticLockingFailureException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body("VERSION_CONFLICT", "다른 요청에서 변경되었습니다. 새로 불러와 주세요."));
    }
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<?> media(HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(415).body(body("UNSUPPORTED_MEDIA_TYPE", "요청의 콘텐츠 형식을 확인해 주세요."));
    }
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<?> method(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(405).body(body("METHOD_NOT_ALLOWED", "지원하지 않는 요청 방법입니다."));
    }
    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<?> missing(NoResourceFoundException ex) {
        return ResponseEntity.status(404).body(body("NOT_FOUND", "요청한 항목을 찾을 수 없습니다."));
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<?> unexpected(Exception ex) {
        // Error events omit exception messages/arguments, which can contain personal content or DB values.
        LOG.error("API failure type={}", ex.getClass().getSimpleName());
        return ResponseEntity.status(500).body(body("INTERNAL_ERROR", "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요."));
    }
}
