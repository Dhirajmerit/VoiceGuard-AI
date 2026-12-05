package com.voiceguard.messaging.service;

import com.voiceguard.audit.dto.AuditResponse;
import com.voiceguard.audit.model.AuditStatus;
import com.voiceguard.audit.service.AuditService;
import com.voiceguard.messaging.dto.AuditJobMessage;
import com.voiceguard.messaging.model.AuditJob;
import com.voiceguard.messaging.model.AuditJobStatus;
import com.voiceguard.messaging.repository.AuditJobRepository;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Executes queued audit jobs with bounded retry tracking and dead-letter escalation (INV-02, INV-07).
 */
@Component
public class AuditJobProcessor {

    private static final Logger log = LoggerFactory.getLogger(AuditJobProcessor.class);

    public enum AttemptResult {
        COMPLETED,
        RETRY_SCHEDULED,
        DEAD_LETTERED
    }

    private final AuditJobRepository auditJobRepository;
    private final AuditService auditService;

    public AuditJobProcessor(AuditJobRepository auditJobRepository, AuditService auditService) {
        this.auditJobRepository = auditJobRepository;
        this.auditService = auditService;
    }

    /**
     * Processes a single delivery attempt for a queued audit job and updates observable job state.
     */
    public AttemptResult processAttempt(AuditJobMessage message) {
        AuditJob job = auditJobRepository.findById(message.jobId()).orElse(null);
        if (job == null) {
            log.warn("Received audit job message for unknown jobId={}", message.jobId());
            return AttemptResult.DEAD_LETTERED;
        }
        if (job.getStatus() == AuditJobStatus.COMPLETED) {
            return AttemptResult.COMPLETED;
        }

        OffsetDateTime startedAt = OffsetDateTime.now(ZoneOffset.UTC);
        if (job.getStartedAt() == null) {
            job.setStartedAt(startedAt);
            long delayMs = Math.max(0L, Duration.between(job.getQueuedAt(), startedAt).toMillis());
            job.setQueueDelayMs(delayMs);
        }
        job.setStatus(AuditJobStatus.PROCESSING);
        job.setAttemptCount(job.getAttemptCount() + 1);
        auditJobRepository.save(job);

        try {
            AuditResponse auditResult = auditService.evaluateConversation(message.conversationId());
            if (auditResult.status() == AuditStatus.COMPLETED) {
                job.setStatus(AuditJobStatus.COMPLETED);
                job.setCompletedAt(OffsetDateTime.now(ZoneOffset.UTC));
                job.setLastError(null);
                auditJobRepository.save(job);
                return AttemptResult.COMPLETED;
            }
            return handleFailure(job, auditResult.failureReason() != null
                    ? auditResult.failureReason()
                    : "Audit ended in non-completed status: " + auditResult.status());
        } catch (RuntimeException ex) {
            String error = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            log.error("Audit job {} failed on attempt {}: {}", job.getId(), job.getAttemptCount(), error);
            return handleFailure(job, error);
        }
    }

    private AttemptResult handleFailure(AuditJob job, String error) {
        job.setLastError(error);
        if (job.getAttemptCount() < job.getMaxAttempts()) {
            job.setStatus(AuditJobStatus.RETRY_SCHEDULED);
            auditJobRepository.save(job);
            return AttemptResult.RETRY_SCHEDULED;
        }
        job.setStatus(AuditJobStatus.DEAD_LETTERED);
        job.setCompletedAt(OffsetDateTime.now(ZoneOffset.UTC));
        auditJobRepository.save(job);
        return AttemptResult.DEAD_LETTERED;
    }
}
