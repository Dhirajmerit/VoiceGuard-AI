package com.voiceguard.messaging.service;

import com.voiceguard.messaging.dto.AuditJobMessage;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * In-process asynchronous job dispatcher used when RabbitMQ is disabled (e.g., dev and test profiles).
 */
@Component
@ConditionalOnProperty(name = "voiceguard.messaging.mode", havingValue = "local", matchIfMissing = true)
public class LocalAsyncAuditJobDispatcher implements AuditJobDispatcher {

    private static final Logger log = LoggerFactory.getLogger(LocalAsyncAuditJobDispatcher.class);

    private final AuditJobProcessor auditJobProcessor;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);

    public LocalAsyncAuditJobDispatcher(AuditJobProcessor auditJobProcessor) {
        this.auditJobProcessor = auditJobProcessor;
    }

    @Override
    public void dispatch(AuditJobMessage message) {
        executor.submit(() -> runWithBoundedRetries(message));
    }

    private void runWithBoundedRetries(AuditJobMessage message) {
        try {
            AuditJobProcessor.AttemptResult result = auditJobProcessor.processAttempt(message);
            while (result == AuditJobProcessor.AttemptResult.RETRY_SCHEDULED) {
                result = auditJobProcessor.processAttempt(message);
            }
        } catch (Exception ex) {
            log.error("Unexpected failure in local async dispatcher for jobId={}", message.jobId(), ex);
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
