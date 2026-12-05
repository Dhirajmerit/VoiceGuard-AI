package com.voiceguard.messaging.service;

import com.voiceguard.conversation.model.Conversation;
import com.voiceguard.conversation.model.ConversationStatus;
import com.voiceguard.conversation.repository.ConversationRepository;
import com.voiceguard.conversation.service.ConversationNotFoundException;
import com.voiceguard.messaging.config.MessagingProperties;
import com.voiceguard.messaging.dto.AuditJobMessage;
import com.voiceguard.messaging.dto.AuditJobResponse;
import com.voiceguard.messaging.model.AuditJob;
import com.voiceguard.messaging.model.AuditJobStatus;
import com.voiceguard.messaging.repository.AuditJobRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Manages enqueueing, monitoring, and recovery of asynchronous audit jobs (INV-02, INV-07).
 */
@Service
public class AuditJobService {

    private final AuditJobRepository auditJobRepository;
    private final ConversationRepository conversationRepository;
    private final AuditJobDispatcher dispatcher;
    private final MessagingProperties properties;
    private final int maxAttempts;

    public AuditJobService(
            AuditJobRepository auditJobRepository,
            ConversationRepository conversationRepository,
            AuditJobDispatcher dispatcher,
            MessagingProperties properties,
            @Value("${voiceguard.audit.max-attempts:3}") int maxAttempts
    ) {
        this.auditJobRepository = auditJobRepository;
        this.conversationRepository = conversationRepository;
        this.dispatcher = dispatcher;
        this.properties = properties;
        this.maxAttempts = maxAttempts;
    }

    /**
     * Enqueues a conversation for asynchronous safety auditing and dispatches after commit.
     */
    @Transactional
    public AuditJobResponse enqueueConversation(UUID conversationId) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(conversationId));

        AuditJob existing = auditJobRepository.findByConversation_Id(conversationId).orElse(null);
        if (existing != null && (existing.getStatus() == AuditJobStatus.COMPLETED
                || existing.getStatus() == AuditJobStatus.QUEUED
                || existing.getStatus() == AuditJobStatus.PROCESSING)) {
            return toResponse(existing);
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        AuditJob job;
        if (existing != null) {
            job = existing;
            job.setStatus(AuditJobStatus.QUEUED);
            job.setAttemptCount(0);
            job.setMaxAttempts(maxAttempts);
            job.setLastError(null);
            job.setQueuedAt(now);
            job.setStartedAt(null);
            job.setCompletedAt(null);
            job.setQueueDelayMs(null);
        } else {
            job = new AuditJob(
                    UUID.randomUUID(),
                    conversation,
                    AuditJobStatus.QUEUED,
                    maxAttempts,
                    properties.queue(),
                    properties.routingKey(),
                    now
            );
        }

        conversation.setStatus(ConversationStatus.QUEUED);
        conversationRepository.save(conversation);
        AuditJob saved = auditJobRepository.saveAndFlush(job);

        dispatchAfterCommit(new AuditJobMessage(saved.getId(), conversationId, now));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public AuditJobResponse getJob(UUID jobId) {
        AuditJob job = auditJobRepository.findById(jobId)
                .orElseThrow(() -> new AuditJobNotFoundException(jobId));
        return toResponse(job);
    }

    @Transactional(readOnly = true)
    public AuditJobResponse getJobByConversation(UUID conversationId) {
        AuditJob job = auditJobRepository.findByConversation_Id(conversationId)
                .orElseThrow(() -> new AuditJobNotFoundException("Audit job not found for conversation: " + conversationId));
        return toResponse(job);
    }

    @Transactional(readOnly = true)
    public Page<AuditJobResponse> listJobs(AuditJobStatus status, Pageable pageable) {
        Page<AuditJob> page = status != null
                ? auditJobRepository.findByStatus(status, pageable)
                : auditJobRepository.findAll(pageable);
        return page.map(this::toResponse);
    }

    /**
     * Re-queues a specific dead-lettered or failed job (INV-07).
     */
    @Transactional
    public AuditJobResponse retryJob(UUID jobId) {
        AuditJob job = auditJobRepository.findById(jobId)
                .orElseThrow(() -> new AuditJobNotFoundException(jobId));
        return enqueueConversation(job.getConversation().getId());
    }

    /**
     * Re-queues all dead-lettered jobs for recovery (INV-07).
     */
    @Transactional
    public List<AuditJobResponse> retryDeadLetteredJobs() {
        List<AuditJob> deadLettered = auditJobRepository.findByStatus(AuditJobStatus.DEAD_LETTERED);
        List<AuditJobResponse> retried = new ArrayList<>(deadLettered.size());
        for (AuditJob job : deadLettered) {
            retried.add(enqueueConversation(job.getConversation().getId()));
        }
        return retried;
    }

    private void dispatchAfterCommit(AuditJobMessage message) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatcher.dispatch(message);
                }
            });
        } else {
            dispatcher.dispatch(message);
        }
    }

    private AuditJobResponse toResponse(AuditJob job) {
        return new AuditJobResponse(
                job.getId(),
                job.getConversation().getId(),
                job.getConversation().getExternalId(),
                job.getStatus(),
                job.getAttemptCount(),
                job.getMaxAttempts(),
                job.getQueueName(),
                job.getRoutingKey(),
                job.getLastError(),
                job.getQueuedAt(),
                job.getStartedAt(),
                job.getCompletedAt(),
                job.getQueueDelayMs(),
                job.getUpdatedAt()
        );
    }
}
