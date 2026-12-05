package com.voiceguard.audit.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.voiceguard.audit.model.AuditEventType;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Audit processing and human-review history entry.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditEventResponse(
        UUID id,
        AuditEventType eventType,
        String actor,
        String detailsJson,
        OffsetDateTime createdAt
) {
}
