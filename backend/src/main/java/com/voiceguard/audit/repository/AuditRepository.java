package com.voiceguard.audit.repository;

import com.voiceguard.audit.model.Audit;
import com.voiceguard.audit.model.AuditStatus;
import com.voiceguard.audit.model.AuditVerdict;
import com.voiceguard.policy.model.Severity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for {@link Audit} evaluation records.
 */
public interface AuditRepository extends JpaRepository<Audit, UUID> {

    Optional<Audit> findByConversation_Id(UUID conversationId);

    Page<Audit> findByStatus(AuditStatus status, Pageable pageable);

    Page<Audit> findByVerdict(AuditVerdict verdict, Pageable pageable);

    Page<Audit> findByHighestSeverity(Severity highestSeverity, Pageable pageable);

    Page<Audit> findByStatusAndVerdict(AuditStatus status, AuditVerdict verdict, Pageable pageable);
}
