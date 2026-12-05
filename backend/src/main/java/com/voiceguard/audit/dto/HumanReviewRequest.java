package com.voiceguard.audit.dto;

import com.voiceguard.audit.model.ReviewDecision;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload for submitting a human review decision on an audit.
 */
public record HumanReviewRequest(
        @NotBlank(message = "reviewedBy must not be blank")
        @Size(max = 128, message = "reviewedBy must not exceed 128 characters")
        String reviewedBy,

        @NotNull(message = "decision is required")
        ReviewDecision decision,

        @Size(max = 2000, message = "notes must not exceed 2000 characters")
        String notes
) {
}
