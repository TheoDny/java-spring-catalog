package com.catalog.common.error;

import java.util.Map;

import org.springframework.http.HttpStatus;

public final class Errors {

    private Errors() {
    }

    public static ApiException of(HttpStatus status, ErrorCode code, String message) {
        return new ApiException(status, code, message);
    }

    public static ApiException of(HttpStatus status, ErrorCode code, String message, Map<String, Object> details) {
        return new ApiException(status, code, message, details);
    }

    public static ApiException validation(String message) {
        return of(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION, message);
    }

    public static ApiException notFound() {
        return of(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Resource not found.");
    }

    public static ApiException unauthenticated() {
        return of(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, "Authentication required.");
    }

    public static ApiException forbidden() {
        return of(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, "Not allowed.");
    }

    public static ApiException conflict(ErrorCode code, String message) {
        return of(HttpStatus.CONFLICT, code, message);
    }

    public static ApiException conflict(ErrorCode code, String message, java.util.Map<String, Object> details) {
        return of(HttpStatus.CONFLICT, code, message, details);
    }
}
