package com.voiceguard.messaging.repository;

import com.voiceguard.messaging.model.AuditJob;
import com.voiceguard.messaging.model.AuditJobStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for querying and recovering asynchronous {@link AuditJob} records.
 */
public interface AuditJobRepository extends JpaRepository<AuditJob, UUID> {

    Optional<AuditJob> findByConversation_Id(UUID conversationId);

    Page<AuditJob> findByStatus(AuditJobStatus status, Pageable pageable);

    List<AuditJob> findByStatus(AuditJobStatus status);
}
