package com.voiceguard.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * Standard error payload returned by VoiceGuard REST endpoints.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        String error,
        String message,
        int status,
        String path,
        OffsetDateTime timestamp,
        Map<String, String> details
) {
}
