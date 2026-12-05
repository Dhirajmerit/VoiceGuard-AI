package com.voiceguard.conversation.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Persistent record of an ingested voice-agent conversation transcript and metadata.
 */
@Entity
@Table(
        name = "conversations",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_conversations_external_id", columnNames = "external_id")
        }
)
public class Conversation {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "external_id", nullable = false, length = 128)
    private String externalId;

    @Column(name = "agent_id", nullable = false, length = 128)
    private String agentId;

    @Column(name = "customer_id", length = 128)
    private String customerId;

    @Column(name = "channel", nullable = false, length = 32)
    private String channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private ConversationStatus status;

    @Column(name = "turn_count", nullable = false)
    private int turnCount;

    @Column(name = "transcript_json", nullable = false, columnDefinition = "TEXT")
    private String transcriptJson;

    @Column(name = "transcript_hash", nullable = false, length = 64)
    private String transcriptHash;

    @Column(name = "metadata_json", columnDefinition = "TEXT")
    private String metadataJson;

    @Column(name = "call_started_at")
    private OffsetDateTime callStartedAt;

    @Column(name = "call_ended_at")
    private OffsetDateTime callEndedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected Conversation() {
    }

    public Conversation(
            UUID id,
            String externalId,
            String agentId,
            String customerId,
            String channel,
            ConversationStatus status,
            int turnCount,
            String transcriptJson,
            String transcriptHash,
            String metadataJson,
            OffsetDateTime callStartedAt,
            OffsetDateTime callEndedAt
    ) {
        this.id = id;
        this.externalId = externalId;
        this.agentId = agentId;
        this.customerId = customerId;
        this.channel = channel;
        this.status = status;
        this.turnCount = turnCount;
        this.transcriptJson = transcriptJson;
        this.transcriptHash = transcriptHash;
        this.metadataJson = metadataJson;
        this.callStartedAt = callStartedAt;
        this.callEndedAt = callEndedAt;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.createdAt == null) {
            this.createdAt = now;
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

    public String getExternalId() {
        return externalId;
    }

    public String getAgentId() {
        return agentId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getChannel() {
        return channel;
    }

    public ConversationStatus getStatus() {
        return status;
    }

    public void setStatus(ConversationStatus status) {
        this.status = status;
    }

    public int getTurnCount() {
        return turnCount;
    }

    public String getTranscriptJson() {
        return transcriptJson;
    }

    public String getTranscriptHash() {
        return transcriptHash;
    }

    public String getMetadataJson() {
        return metadataJson;
    }

    public OffsetDateTime getCallStartedAt() {
        return callStartedAt;
    }

    public OffsetDateTime getCallEndedAt() {
        return callEndedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
