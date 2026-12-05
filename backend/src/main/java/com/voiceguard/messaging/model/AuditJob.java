package com.voiceguard.messaging.model;

import com.voiceguard.conversation.model.Conversation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Persistent tracking record for queued, retried, completed, or dead-lettered audit jobs (INV-02, INV-07).
 */
@Entity
@Table(
        name = "audit_jobs",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_audit_jobs_conversation_id", columnNames = "conversation_id")
        }
)
public class AuditJob {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
    private Conversation conversation;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private AuditJobStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "queue_name", nullable = false, length = 128)
    private String queueName;

    @Column(name = "routing_key", nullable = false, length = 128)
    private String routingKey;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "queued_at", nullable = false)
    private OffsetDateTime queuedAt;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "queue_delay_ms")
    private Long queueDelayMs;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected AuditJob() {
    }

    public AuditJob(
            UUID id,
            Conversation conversation,
            AuditJobStatus status,
            int maxAttempts,
            String queueName,
            String routingKey,
            OffsetDateTime queuedAt
    ) {
        this.id = id;
        this.conversation = conversation;
        this.status = status;
        this.attemptCount = 0;
        this.maxAttempts = maxAttempts;
        this.queueName = queueName;
        this.routingKey = routingKey;
        this.queuedAt = queuedAt;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.queuedAt == null) {
            this.queuedAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public AuditJobStatus getStatus() {
        return status;
    }

    public void setStatus(AuditJobStatus status) {
        this.status = status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public void setAttemptCount(int attemptCount) {
        this.attemptCount = attemptCount;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public String getQueueName() {
        return queueName;
    }

    public String getRoutingKey() {
        return routingKey;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public OffsetDateTime getQueuedAt() {
        return queuedAt;
    }

    public void setQueuedAt(OffsetDateTime queuedAt) {
        this.queuedAt = queuedAt;
    }

    public OffsetDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(OffsetDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public OffsetDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(OffsetDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public Long getQueueDelayMs() {
        return queueDelayMs;
    }

    public void setQueueDelayMs(Long queueDelayMs) {
        this.queueDelayMs = queueDelayMs;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
