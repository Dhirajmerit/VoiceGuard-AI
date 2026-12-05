package com.voiceguard.audit.repository;

import com.voiceguard.audit.model.Violation;
import com.voiceguard.policy.model.Severity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for persisted {@link Violation} findings.
 */
public interface ViolationRepository extends JpaRepository<Violation, UUID> {

    List<Violation> findByAudit_IdOrderByTurnIndexAscCreatedAtAsc(UUID auditId);

    void deleteByAudit_Id(UUID auditId);

    Page<Violation> findBySeverity(Severity severity, Pageable pageable);

    Page<Violation> findByPolicy_Id(UUID policyId, Pageable pageable);

    Page<Violation> findByAudit_Id(UUID auditId, Pageable pageable);
}
