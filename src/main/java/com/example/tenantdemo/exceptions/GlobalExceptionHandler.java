package com.example.tenantdemo.exceptions;

import com.example.tenantdemo.dto.CommonResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(TenantDatabaseException.class)
    public ResponseEntity<CommonResponse> handleTenantDatabaseException(TenantDatabaseException ex) {
        return ResponseEntity.status(500).body(
                new CommonResponse(500, "Tenant database error: " + ex.getMessage(), null));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<CommonResponse> handleValidationException(MethodArgumentNotValidException ex) {
        String errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return ResponseEntity.status(400).body(new CommonResponse(400, errors, null));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<CommonResponse> handleRuntimeException(RuntimeException ex) {
        return ResponseEntity.status(500).body(
                new CommonResponse(500, ex.getMessage(), null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<CommonResponse> handleException(Exception ex) {
        return ResponseEntity.status(500).body(
                new CommonResponse(500, "Internal server error", null));
    }
}
