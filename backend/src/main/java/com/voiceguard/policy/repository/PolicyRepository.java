package com.voiceguard.policy.repository;

import com.voiceguard.policy.model.Policy;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for versioned safety policy definitions.
 */
public interface PolicyRepository extends JpaRepository<Policy, UUID> {

    List<Policy> findByActiveTrueOrderByPolicyCodeAsc();

    List<Policy> findByPolicyCodeOrderByVersionDesc(String policyCode);

    Optional<Policy> findTopByPolicyCodeOrderByVersionDesc(String policyCode);

    List<Policy> findAllByOrderByPolicyCodeAscVersionDesc();
}
