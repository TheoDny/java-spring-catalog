package com.catalog.common.error;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogActorKind;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.SecurityHelper;
import com.catalog.identity.CatalogPrincipal;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ApplicationLogService applicationLogs;

    public GlobalExceptionHandler(ApplicationLogService applicationLogs) {
        this.applicationLogs = applicationLogs;
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorBody> handleApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(ErrorBody.of(ex.getCode(), ex.getMessage(), ex.getDetails()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorBody> handleValidation(MethodArgumentNotValidException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorBody.of(ErrorCode.VALIDATION, "Request validation failed.", Map.of()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorBody> handleBadRequest(Exception ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorBody.of(ErrorCode.VALIDATION, "Malformed request.", Map.of()));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorBody> handleAuth(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorBody.of(ErrorCode.UNAUTHENTICATED, "Authentication required.", Map.of()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorBody> handleDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorBody.of(ErrorCode.FORBIDDEN, "Not allowed.", Map.of()));
    }

    /**
     * Unhandled failures must not fall through to `/error` (authenticated → SPA sees 401).
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorBody> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled server error", ex);
        CatalogPrincipal principal = SecurityHelper.optionalPrincipal();
        ApplicationLogActorKind actorKind =
                principal == null ? ApplicationLogActorKind.GUEST : ApplicationLogActorKind.ACCOUNT;
        applicationLogs.recordError(
                ApplicationLogAction.HTTP_UNHANDLED,
                actorKind,
                principal == null ? null : principal.accountId(),
                null,
                null,
                "Unhandled server error.",
                request.getMethod(),
                request.getRequestURI(),
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                ErrorCode.INTERNAL,
                ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorBody.of(ErrorCode.INTERNAL, "Unexpected error.", Map.of()));
    }
}
