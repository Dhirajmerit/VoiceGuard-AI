package com.voiceguard.common.api;

import com.voiceguard.audit.service.AuditNotFoundException;
import com.voiceguard.conversation.service.ConversationNotFoundException;
import com.voiceguard.conversation.service.DuplicateConversationException;
import com.voiceguard.messaging.service.AuditJobNotFoundException;
import com.voiceguard.policy.service.PolicyNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Centralized REST exception mapping for consistent error responses.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DuplicateConversationException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateConversation(
            DuplicateConversationException ex,
            HttpServletRequest request
    ) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("externalId", ex.getExternalId());
        if (ex.getExistingConversationId() != null) {
            details.put("existingConversationId", ex.getExistingConversationId().toString());
        }
        return build(HttpStatus.CONFLICT, "DUPLICATE_CONVERSATION", ex.getMessage(), request, details);
    }

    @ExceptionHandler(ConversationNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleConversationNotFound(
            ConversationNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "CONVERSATION_NOT_FOUND", ex.getMessage(), request, null);
    }

    @ExceptionHandler(AuditNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleAuditNotFound(
            AuditNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "AUDIT_NOT_FOUND", ex.getMessage(), request, null);
    }

    @ExceptionHandler(PolicyNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handlePolicyNotFound(
            PolicyNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "POLICY_NOT_FOUND", ex.getMessage(), request, null);
    }

    @ExceptionHandler(AuditJobNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleAuditJobNotFound(
            AuditJobNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "AUDIT_JOB_NOT_FOUND", ex.getMessage(), request, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationErrors(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        Map<String, String> details = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            details.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed", request, details);
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            Exception ex,
            HttpServletRequest request
    ) {
        String message = ex instanceof HttpMessageNotReadableException
                ? "Malformed JSON request payload"
                : ex.getMessage();
        return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message, request, null);
    }

    private ResponseEntity<ApiErrorResponse> build(
            HttpStatus status,
            String errorCode,
            String message,
            HttpServletRequest request,
            Map<String, String> details
    ) {
        ApiErrorResponse body = new ApiErrorResponse(
                errorCode,
                message,
                status.value(),
                request.getRequestURI(),
                OffsetDateTime.now(ZoneOffset.UTC),
                details
        );
        return ResponseEntity.status(status).body(body);
    }
}
