package com.voiceguard.audit.repository;

import com.voiceguard.audit.model.AuditEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for append-only {@link AuditEvent} history entries.
 */
public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {

    List<AuditEvent> findByAudit_IdOrderByCreatedAtAsc(UUID auditId);
}
