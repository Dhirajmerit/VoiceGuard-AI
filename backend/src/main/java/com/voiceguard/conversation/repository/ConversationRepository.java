package com.voiceguard.conversation.repository;

import com.voiceguard.conversation.model.Conversation;
import com.voiceguard.conversation.model.ConversationStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link Conversation} persistence and deduplication lookups.
 */
public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByExternalId(String externalId);

    boolean existsByExternalId(String externalId);

    Page<Conversation> findByStatus(ConversationStatus status, Pageable pageable);

    Page<Conversation> findByAgentId(String agentId, Pageable pageable);

    Page<Conversation> findByStatusAndAgentId(ConversationStatus status, String agentId, Pageable pageable);
}
