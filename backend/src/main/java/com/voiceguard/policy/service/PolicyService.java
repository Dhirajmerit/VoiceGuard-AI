package com.voiceguard.policy.service;

import com.voiceguard.audit.engine.DeterministicRuleEngine;
import com.voiceguard.audit.engine.RuleConfig;
import com.voiceguard.policy.dto.CreatePolicyRequest;
import com.voiceguard.policy.dto.PolicyResponse;
import com.voiceguard.policy.model.Policy;
import com.voiceguard.policy.repository.PolicyRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Manages versioned policy configurations while preserving historical versions for INV-06.
 */
@Service
public class PolicyService {

    private final PolicyRepository policyRepository;
    private final DeterministicRuleEngine deterministicRuleEngine;
    private final ObjectMapper objectMapper;

    public PolicyService(
            PolicyRepository policyRepository,
            DeterministicRuleEngine deterministicRuleEngine,
            ObjectMapper objectMapper
    ) {
        this.policyRepository = policyRepository;
        this.deterministicRuleEngine = deterministicRuleEngine;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<PolicyResponse> listPolicies(boolean activeOnly) {
        List<Policy> policies = activeOnly
                ? policyRepository.findByActiveTrueOrderByPolicyCodeAsc()
                : policyRepository.findAllByOrderByPolicyCodeAscVersionDesc();
        return policies.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public PolicyResponse getPolicy(UUID id) {
        Policy policy = policyRepository.findById(id)
                .orElseThrow(() -> new PolicyNotFoundException(id));
        return toResponse(policy);
    }

    /**
     * Publishes a new immutable version of a policyCode without mutating prior versions (INV-06).
     */
    @Transactional
    public PolicyResponse createPolicyVersion(CreatePolicyRequest request) {
        String normalizedCode = request.policyCode().trim().toUpperCase();
        String ruleConfigJson = objectMapper.writeValueAsString(request.ruleConfig());
        deterministicRuleEngine.parseAndValidateConfig(request.ruleType(), ruleConfigJson);

        boolean activateNew = request.active() == null || request.active();
        int nextVersion = policyRepository.findTopByPolicyCodeOrderByVersionDesc(normalizedCode)
                .map(existing -> existing.getVersion() + 1)
                .orElse(1);

        if (activateNew) {
            List<Policy> priorVersions = policyRepository.findByPolicyCodeOrderByVersionDesc(normalizedCode);
            for (Policy prior : priorVersions) {
                if (prior.isActive()) {
                    prior.setActive(false);
                }
            }
            policyRepository.saveAll(priorVersions);
        }

        Policy created = new Policy(
                UUID.randomUUID(),
                normalizedCode,
                nextVersion,
                request.name().trim(),
                request.description().trim(),
                request.severity(),
                request.ruleType(),
                ruleConfigJson,
                request.recommendedAction().trim(),
                activateNew
        );

        return toResponse(policyRepository.save(created));
    }

    @Transactional
    public PolicyResponse deactivatePolicy(UUID id) {
        Policy policy = policyRepository.findById(id)
                .orElseThrow(() -> new PolicyNotFoundException(id));
        policy.setActive(false);
        return toResponse(policyRepository.save(policy));
    }

    private PolicyResponse toResponse(Policy policy) {
        RuleConfig config = objectMapper.readValue(policy.getRuleConfigJson(), RuleConfig.class);
        return new PolicyResponse(
                policy.getId(),
                policy.getPolicyCode(),
                policy.getVersion(),
                policy.getName(),
                policy.getDescription(),
                policy.getSeverity(),
                policy.getRuleType(),
                config,
                policy.getRecommendedAction(),
                policy.isActive(),
                policy.getCreatedAt()
        );
    }
}
