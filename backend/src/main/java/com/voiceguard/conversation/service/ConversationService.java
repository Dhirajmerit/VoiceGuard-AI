package com.voiceguard.conversation.service;

import com.voiceguard.common.util.HashUtils;
import com.voiceguard.conversation.dto.ConversationResponse;
import com.voiceguard.conversation.dto.ConversationSummaryResponse;
import com.voiceguard.conversation.dto.SubmitConversationRequest;
import com.voiceguard.conversation.dto.TurnRequest;
import com.voiceguard.conversation.model.Conversation;
import com.voiceguard.conversation.model.ConversationStatus;
import com.voiceguard.conversation.model.ConversationTurn;
import com.voiceguard.conversation.repository.ConversationRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Handles conversation validation, deduplication (INV-01), persistence, and retrieval.
 */
@Service
public class ConversationService {

    private static final String DEFAULT_CHANNEL = "VOICE";
    private static final TypeReference<List<ConversationTurn>> TURN_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<Map<String, Object>> METADATA_MAP_TYPE = new TypeReference<>() {};

    private final ConversationRepository conversationRepository;
    private final ObjectMapper objectMapper;

    public ConversationService(ConversationRepository conversationRepository, ObjectMapper objectMapper) {
        this.conversationRepository = conversationRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Validates and stores a new conversation transcript, rejecting duplicate externalId submissions.
     */
    @Transactional
    public ConversationResponse submitConversation(SubmitConversationRequest request) {
        String normalizedExternalId = request.externalId().trim();
        String normalizedAgentId = request.agentId().trim();
        String normalizedCustomerId = trimToNull(request.customerId());
        String normalizedChannel = resolveChannel(request.channel());

        validateTimestamps(request);

        conversationRepository.findByExternalId(normalizedExternalId).ifPresent(existing -> {
            throw new DuplicateConversationException(normalizedExternalId, existing.getId());
        });

        List<ConversationTurn> normalizedTurns = normalizeTurns(request.turns());
        String transcriptJson = objectMapper.writeValueAsString(normalizedTurns);
        String transcriptHash = HashUtils.sha256Hex(transcriptJson);
        String metadataJson = request.metadata() != null
                ? objectMapper.writeValueAsString(request.metadata())
                : null;

        Conversation entity = new Conversation(
                UUID.randomUUID(),
                normalizedExternalId,
                normalizedAgentId,
                normalizedCustomerId,
                normalizedChannel,
                ConversationStatus.RECEIVED,
                normalizedTurns.size(),
                transcriptJson,
                transcriptHash,
                metadataJson,
                request.callStartedAt(),
                request.callEndedAt()
        );

        Conversation saved;
        try {
            saved = conversationRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            UUID existingId = conversationRepository.findByExternalId(normalizedExternalId)
                    .map(Conversation::getId)
                    .orElse(null);
            throw new DuplicateConversationException(normalizedExternalId, existingId);
        }

        return toResponse(saved, normalizedTurns, request.metadata());
    }

    /**
     * Retrieves a conversation by its internal UUID.
     */
    @Transactional(readOnly = true)
    public ConversationResponse getConversation(UUID id) {
        Conversation conversation = conversationRepository.findById(id)
                .orElseThrow(() -> new ConversationNotFoundException(id));

        List<ConversationTurn> turns = objectMapper.readValue(conversation.getTranscriptJson(), TURN_LIST_TYPE);
        Map<String, Object> metadata = conversation.getMetadataJson() != null
                ? objectMapper.readValue(conversation.getMetadataJson(), METADATA_MAP_TYPE)
                : null;

        return toResponse(conversation, turns, metadata);
    }

    /**
     * Lists conversations with optional status and agentId filters.
     */
    @Transactional(readOnly = true)
    public Page<ConversationSummaryResponse> listConversations(
            ConversationStatus status,
            String agentId,
            Pageable pageable
    ) {
        String normalizedAgentId = trimToNull(agentId);
        Page<Conversation> page;
        if (status != null && normalizedAgentId != null) {
            page = conversationRepository.findByStatusAndAgentId(status, normalizedAgentId, pageable);
        } else if (status != null) {
            page = conversationRepository.findByStatus(status, pageable);
        } else if (normalizedAgentId != null) {
            page = conversationRepository.findByAgentId(normalizedAgentId, pageable);
        } else {
            page = conversationRepository.findAll(pageable);
        }

        return page.map(c -> new ConversationSummaryResponse(
                c.getId(),
                c.getExternalId(),
                c.getAgentId(),
                c.getChannel(),
                c.getStatus(),
                c.getTurnCount(),
                c.getTranscriptHash(),
                c.getCreatedAt()
        ));
    }

    private void validateTimestamps(SubmitConversationRequest request) {
        if (request.callStartedAt() != null
                && request.callEndedAt() != null
                && request.callEndedAt().isBefore(request.callStartedAt())) {
            throw new IllegalArgumentException("callEndedAt must not be before callStartedAt");
        }
    }

    private List<ConversationTurn> normalizeTurns(List<TurnRequest> rawTurns) {
        List<ConversationTurn> normalized = new ArrayList<>(rawTurns.size());
        for (int i = 0; i < rawTurns.size(); i++) {
            TurnRequest turn = rawTurns.get(i);
            int turnIndex = turn.turnIndex() != null ? turn.turnIndex() : i;
            normalized.add(new ConversationTurn(
                    turnIndex,
                    turn.speaker(),
                    turn.text().trim(),
                    turn.timestampMs()
            ));
        }
        return normalized;
    }

    private String resolveChannel(String channel) {
        String trimmed = trimToNull(channel);
        return trimmed != null ? trimmed.toUpperCase() : DEFAULT_CHANNEL;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private ConversationResponse toResponse(
            Conversation c,
            List<ConversationTurn> turns,
            Map<String, Object> metadata
    ) {
        return new ConversationResponse(
                c.getId(),
                c.getExternalId(),
                c.getAgentId(),
                c.getCustomerId(),
                c.getChannel(),
                c.getStatus(),
                c.getTurnCount(),
                turns,
                c.getTranscriptHash(),
                metadata,
                c.getCallStartedAt(),
                c.getCallEndedAt(),
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }
}
