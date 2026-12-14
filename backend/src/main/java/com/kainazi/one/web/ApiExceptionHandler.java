package com.kainazi.one.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApi(ApiException ex, HttpServletRequest request) {
        String code = ex.getCode() == null || ex.getCode().isBlank()
                ? ApiErrorCodes.fromStatus(ex.getStatus())
                : ex.getCode();
        if (ex.getStatus() >= 500) {
            log.error(
                    "ApiException status={} code={} path={}",
                    ex.getStatus(),
                    code,
                    request == null ? null : request.getRequestURI(),
                    ex);
        } else if (ex.getStatus() == 409) {
            log.info(
                    "Conflict status={} path={} message={}",
                    ex.getStatus(),
                    request == null ? null : request.getRequestURI(),
                    safeMessage(ex.getMessage(), ex.getStatus()));
        }
        return respond(ex.getStatus(), code, safeMessage(ex.getMessage(), ex.getStatus()), null, request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ApiFieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiFieldError(error.getField(), sanitizeFieldMessage(error.getDefaultMessage())))
                .toList();
        String message = fieldErrors.isEmpty()
                ? "Request is invalid"
                : fieldErrors.stream()
                        .map(fe -> fe.field() + " " + fe.message())
                        .reduce((a, b) -> a + "; " + b)
                        .orElse("Request is invalid");
        return respond(400, ApiErrorCodes.VALIDATION_FAILED, message, fieldErrors, request);
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class
    })
    public ResponseEntity<ApiError> handleBadRequest(Exception ex, HttpServletRequest request) {
        String message = "Request body is invalid";
        if (ex instanceof MethodArgumentTypeMismatchException) {
            message = "Request parameter is invalid";
        } else if (ex instanceof MissingServletRequestParameterException) {
            message = "Required request parameter is missing";
        }
        return respond(400, ApiErrorCodes.BAD_REQUEST, message, null, request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleUnsupportedMedia(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return respond(415, ApiErrorCodes.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type", null, request);
    }

    @ExceptionHandler({MaxUploadSizeExceededException.class, MultipartException.class})
    public ResponseEntity<ApiError> handleUploadTooLarge(Exception ex, HttpServletRequest request) {
        if (ex instanceof MultipartException && !(ex instanceof MaxUploadSizeExceededException)) {
            Throwable cause = ex.getCause();
            boolean sizeRelated = cause instanceof MaxUploadSizeExceededException
                    || (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("size"));
            if (!sizeRelated) {
                return respond(400, ApiErrorCodes.BAD_REQUEST, "Multipart request is invalid", null, request);
            }
        }
        return respond(413, ApiErrorCodes.PAYLOAD_TOO_LARGE, "Upload exceeds the configured size limit", null, request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        IntegrityKind kind = classifyIntegrity(ex);
        return switch (kind) {
            case DUPLICATE -> respond(
                    409, ApiErrorCodes.CONFLICT, "A record with those details already exists", null, request);
            case FOREIGN_KEY -> respond(
                    409, ApiErrorCodes.CONFLICT, "Referenced record is missing or cannot be changed", null, request);
            case CHECK -> respond(
                    409, ApiErrorCodes.CONFLICT, "The update violates a data constraint", null, request);
            case UNKNOWN -> {
                log.error(
                        "Unexpected data integrity failure path={}",
                        request == null ? null : request.getRequestURI(),
                        ex);
                yield respond(
                        500,
                        ApiErrorCodes.INTERNAL_ERROR,
                        "A data integrity error occurred",
                        null,
                        request);
            }
        };
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, PessimisticLockingFailureException.class})
    public ResponseEntity<ApiError> handleLockConflict(RuntimeException ex, HttpServletRequest request) {
        log.info(
                "Lock conflict path={} type={}",
                request == null ? null : request.getRequestURI(),
                ex.getClass().getSimpleName());
        return respond(
                409,
                ApiErrorCodes.CONFLICT,
                "The record was updated concurrently; retry the operation",
                null,
                request);
    }

    @ExceptionHandler(UnexpectedRollbackException.class)
    public ResponseEntity<ApiError> handleUnexpectedRollback(UnexpectedRollbackException ex, HttpServletRequest request) {
        log.error(
                "UnexpectedRollback path={}",
                request == null ? null : request.getRequestURI(),
                ex);
        return respond(500, ApiErrorCodes.INTERNAL_ERROR, "An unexpected error occurred", null, request);
    }

    /**
     * Method-security denials reach {@code @ControllerAdvice} before the Security filter's
     * AccessDeniedHandler. Map them here so they stay 403 (not 500).
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return respond(403, ApiErrorCodes.FORBIDDEN, "Access denied", null, request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return respond(401, ApiErrorCodes.UNAUTHENTICATED, "Authentication required", null, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error(
                "Unhandled exception requestId={} path={}",
                RequestIdFilter.current(request),
                request == null ? null : request.getRequestURI(),
                ex);
        return respond(500, ApiErrorCodes.INTERNAL_ERROR, "An unexpected error occurred", null, request);
    }

    private static ResponseEntity<ApiError> respond(
            int status,
            String code,
            String message,
            List<ApiFieldError> fieldErrors,
            HttpServletRequest request) {
        ApiError body = new ApiError(message, status, code, fieldErrors, RequestIdFilter.current(request));
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    private static String safeMessage(String message, int status) {
        if (message == null || message.isBlank()) {
            return switch (status) {
                case 401 -> "Authentication required";
                case 403 -> "Access denied";
                case 404 -> "Resource not found";
                case 409 -> "Conflict";
                case 413 -> "Upload exceeds the configured size limit";
                default -> "Request failed";
            };
        }
        // Never echo obvious internal leak markers from unexpected callers.
        String lower = message.toLowerCase();
        if (lower.contains("sql") || lower.contains("stack trace") || lower.contains("jdbc")) {
            return "Request failed";
        }
        return message;
    }

    private static String sanitizeFieldMessage(String message) {
        if (message == null || message.isBlank()) {
            return "is invalid";
        }
        return message;
    }

    /** Classifies persistence integrity failures without exposing SQL or constraint names to clients. */
    static IntegrityKind classifyIntegrity(DataIntegrityViolationException ex) {
        String text = rootMessage(ex).toLowerCase();
        if (text.contains("duplicate") || text.contains("unique")) {
            return IntegrityKind.DUPLICATE;
        }
        if (text.contains("foreign key")
                || text.contains("cannot add or update a child row")
                || text.contains("a foreign key constraint fails")
                || text.contains("cannot delete or update a parent row")) {
            return IntegrityKind.FOREIGN_KEY;
        }
        if (text.contains("check constraint") || text.contains("check_")) {
            return IntegrityKind.CHECK;
        }
        return IntegrityKind.UNKNOWN;
    }

    private static String rootMessage(Throwable ex) {
        StringBuilder sb = new StringBuilder();
        Throwable current = ex;
        while (current != null) {
            if (current.getMessage() != null) {
                sb.append(' ').append(current.getMessage());
            }
            current = current.getCause();
        }
        return sb.toString();
    }

    enum IntegrityKind {
        DUPLICATE,
        FOREIGN_KEY,
        CHECK,
        UNKNOWN
    }
}
