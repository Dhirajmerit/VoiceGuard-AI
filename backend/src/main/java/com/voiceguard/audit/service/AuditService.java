package com.voiceguard.audit.service;

import com.voiceguard.audit.dto.AuditEventResponse;
import com.voiceguard.audit.dto.AuditResponse;
import com.voiceguard.audit.dto.AuditSummaryResponse;
import com.voiceguard.audit.dto.HumanReviewRequest;
import com.voiceguard.audit.dto.PolicySnapshotEntry;
import com.voiceguard.audit.dto.ViolationResponse;
import com.voiceguard.audit.engine.ContextualAiEvaluator;
import com.voiceguard.audit.engine.DeterministicRuleEngine;
import com.voiceguard.audit.engine.InvariantVerifier;
import com.voiceguard.audit.engine.RiskScorer;
import com.voiceguard.audit.engine.ViolationCandidate;
import com.voiceguard.audit.model.Audit;
import com.voiceguard.audit.model.AuditEvent;
import com.voiceguard.audit.model.AuditEventType;
import com.voiceguard.audit.model.AuditStatus;
import com.voiceguard.audit.model.AuditVerdict;
import com.voiceguard.audit.model.DetectorSource;
import com.voiceguard.audit.model.Violation;
import com.voiceguard.audit.repository.AuditEventRepository;
import com.voiceguard.audit.repository.AuditRepository;
import com.voiceguard.audit.repository.ViolationRepository;
import com.voiceguard.common.util.HashUtils;
import com.voiceguard.conversation.model.Conversation;
import com.voiceguard.conversation.model.ConversationStatus;
import com.voiceguard.conversation.model.ConversationTurn;
import com.voiceguard.conversation.repository.ConversationRepository;
import com.voiceguard.conversation.service.ConversationNotFoundException;
import com.voiceguard.policy.model.Policy;
import com.voiceguard.policy.model.Severity;
import com.voiceguard.policy.repository.PolicyRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Orchestrates policy evaluation, evidence persistence, invariant verification, and human review.
 */
@Service
public class AuditService {

    private static final String SYSTEM_ACTOR = "voiceguard-audit-engine";
    private static final TypeReference<List<ConversationTurn>> TURN_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<PolicySnapshotEntry>> SNAPSHOT_LIST_TYPE = new TypeReference<>() {};

    private final ConversationRepository conversationRepository;
    private final PolicyRepository policyRepository;
    private final AuditRepository auditRepository;
    private final ViolationRepository violationRepository;
    private final AuditEventRepository auditEventRepository;
    private final DeterministicRuleEngine deterministicRuleEngine;
    private final ContextualAiEvaluator contextualAiEvaluator;
    private final RiskScorer riskScorer;
    private final InvariantVerifier invariantVerifier;
    private final ObjectMapper objectMapper;

    public AuditService(
            ConversationRepository conversationRepository,
            PolicyRepository policyRepository,
            AuditRepository auditRepository,
            ViolationRepository violationRepository,
            AuditEventRepository auditEventRepository,
            DeterministicRuleEngine deterministicRuleEngine,
            ContextualAiEvaluator contextualAiEvaluator,
            RiskScorer riskScorer,
            InvariantVerifier invariantVerifier,
            ObjectMapper objectMapper
    ) {
        this.conversationRepository = conversationRepository;
        this.policyRepository = policyRepository;
        this.auditRepository = auditRepository;
        this.violationRepository = violationRepository;
        this.auditEventRepository = auditEventRepository;
        this.deterministicRuleEngine = deterministicRuleEngine;
        this.contextualAiEvaluator = contextualAiEvaluator;
        this.riskScorer = riskScorer;
        this.invariantVerifier = invariantVerifier;
        this.objectMapper = objectMapper;
    }

    /**
     * Evaluates a conversation against active policies and enforces INV-02 through INV-07.
     */
    @Transactional
    public AuditResponse evaluateConversation(UUID conversationId) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(conversationId));

        Audit existing = auditRepository.findByConversation_Id(conversationId).orElse(null);
        if (existing != null && existing.getStatus() == AuditStatus.COMPLETED) {
            return buildAuditResponse(existing);
        }

        List<Policy> activePolicies = policyRepository.findByActiveTrueOrderByPolicyCodeAsc();
        if (activePolicies.isEmpty()) {
            throw new IllegalStateException("Cannot audit conversation without at least one active policy");
        }

        List<PolicySnapshotEntry> snapshotEntries = activePolicies.stream()
                .map(p -> new PolicySnapshotEntry(
                        p.getId(), p.getPolicyCode(), p.getVersion(), p.getName(), p.getSeverity(), p.getRuleType()
                ))
                .toList();
        String policySnapshotJson = objectMapper.writeValueAsString(snapshotEntries);
        String policyVersionDigest = HashUtils.sha256Hex(policySnapshotJson);
        Set<UUID> snapshotPolicyIds = activePolicies.stream().map(Policy::getId).collect(Collectors.toSet());

        conversation.setStatus(ConversationStatus.PROCESSING);
        conversationRepository.save(conversation);

        boolean isRetry = existing != null;
        Audit audit;
        if (isRetry) {
            audit = existing;
            violationRepository.deleteByAudit_Id(audit.getId());
            violationRepository.flush();
            audit.setStatus(AuditStatus.IN_PROGRESS);
            audit.setPolicySnapshotJson(policySnapshotJson);
            audit.setPolicyVersionDigest(policyVersionDigest);
            audit.setFailureReason(null);
            audit = auditRepository.save(audit);
            recordEvent(audit, AuditEventType.AUDIT_RETRIED, SYSTEM_ACTOR,
                    Map.of("policyVersionDigest", policyVersionDigest));
        } else {
            audit = new Audit(
                    UUID.randomUUID(),
                    conversation,
                    AuditStatus.IN_PROGRESS,
                    AuditVerdict.INDETERMINATE,
                    0,
                    Severity.NONE,
                    0,
                    policySnapshotJson,
                    policyVersionDigest
            );
            audit = auditRepository.save(audit);
        }

        recordEvent(audit, AuditEventType.AUDIT_STARTED, SYSTEM_ACTOR,
                Map.of("conversationId", conversationId.toString(), "policyCount", activePolicies.size()));

        List<ConversationTurn> turns = objectMapper.readValue(conversation.getTranscriptJson(), TURN_LIST_TYPE);
        List<ViolationCandidate> allCandidates = new ArrayList<>();
        String evaluationError = null;

        try {
            List<ViolationCandidate> deterministic = deterministicRuleEngine.evaluate(turns, activePolicies);
            allCandidates.addAll(deterministic);
            recordEvent(audit, AuditEventType.DETERMINISTIC_EVAL_COMPLETED, SYSTEM_ACTOR,
                    Map.of("findings", deterministic.size()));

            List<ViolationCandidate> aiFindings = contextualAiEvaluator.evaluate(conversationId, turns, activePolicies);
            allCandidates.addAll(aiFindings);
            recordEvent(audit, AuditEventType.AI_EVAL_COMPLETED, SYSTEM_ACTOR,
                    Map.of("findings", aiFindings.size()));
        } catch (RuntimeException ex) {
            evaluationError = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            recordEvent(audit, AuditEventType.AI_EVAL_FAILED, SYSTEM_ACTOR, Map.of("error", evaluationError));
        }

        List<Violation> persistedViolations = persistViolations(audit, deduplicateCandidates(allCandidates));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        if (evaluationError != null) {
            // INV-05: Failure cannot silently classify a conversation as SAFE.
            AuditVerdict failSafeVerdict = persistedViolations.isEmpty()
                    ? AuditVerdict.INDETERMINATE
                    : AuditVerdict.VIOLATION_DETECTED;
            RiskScorer.RiskAssessment risk = riskScorer.score(failSafeVerdict, persistedViolations);

            audit.setStatus(AuditStatus.FAILED);
            audit.setVerdict(failSafeVerdict);
            audit.setRiskScore(risk.riskScore());
            audit.setHighestSeverity(risk.highestSeverity());
            audit.setViolationCount(persistedViolations.size());
            audit.setFailureReason(evaluationError);
            audit.setSummary("Evaluation failed safely without marking conversation SAFE: " + evaluationError);
            audit.setEvaluatedAt(now);
            conversation.setStatus(ConversationStatus.FAILED);

            invariantVerifier.verify(audit, conversation, persistedViolations, snapshotPolicyIds);
            auditRepository.save(audit);
            conversationRepository.save(conversation);
            recordEvent(audit, AuditEventType.AUDIT_FAILED, SYSTEM_ACTOR,
                    Map.of("verdict", failSafeVerdict.name(), "reason", evaluationError));
            return buildAuditResponse(audit);
        }

        AuditVerdict verdict = persistedViolations.isEmpty()
                ? AuditVerdict.SAFE
                : AuditVerdict.VIOLATION_DETECTED;
        RiskScorer.RiskAssessment risk = riskScorer.score(verdict, persistedViolations);

        audit.setStatus(AuditStatus.COMPLETED);
        audit.setVerdict(verdict);
        audit.setRiskScore(risk.riskScore());
        audit.setHighestSeverity(risk.highestSeverity());
        audit.setViolationCount(persistedViolations.size());
        audit.setFailureReason(null);
        audit.setEvaluatedAt(now);
        audit.setSummary(buildSummary(verdict, persistedViolations, risk.highestSeverity()));
        conversation.setStatus(ConversationStatus.COMPLETED);

        invariantVerifier.verify(audit, conversation, persistedViolations, snapshotPolicyIds);
        auditRepository.save(audit);
        conversationRepository.save(conversation);

        recordEvent(audit, AuditEventType.INVARIANT_CHECK_PASSED, SYSTEM_ACTOR,
                Map.of("invariantsVerified", List.of("INV-02", "INV-03", "INV-04", "INV-05", "INV-06")));
        recordEvent(audit, AuditEventType.AUDIT_COMPLETED, SYSTEM_ACTOR,
                Map.of("verdict", verdict.name(), "riskScore", risk.riskScore(), "violationCount", persistedViolations.size()));

        return buildAuditResponse(audit);
    }

    @Transactional(readOnly = true)
    public AuditResponse getAudit(UUID id) {
        Audit audit = auditRepository.findById(id)
                .orElseThrow(() -> new AuditNotFoundException(id));
        return buildAuditResponse(audit);
    }

    @Transactional(readOnly = true)
    public AuditResponse getAuditByConversationId(UUID conversationId) {
        Audit audit = auditRepository.findByConversation_Id(conversationId)
                .orElseThrow(() -> new AuditNotFoundException("Audit not found for conversation: " + conversationId));
        return buildAuditResponse(audit);
    }

    @Transactional(readOnly = true)
    public Page<AuditSummaryResponse> listAudits(
            AuditStatus status,
            AuditVerdict verdict,
            Severity highestSeverity,
            Pageable pageable
    ) {
        Page<Audit> page;
        if (status != null && verdict != null) {
            page = auditRepository.findByStatusAndVerdict(status, verdict, pageable);
        } else if (status != null) {
            page = auditRepository.findByStatus(status, pageable);
        } else if (verdict != null) {
            page = auditRepository.findByVerdict(verdict, pageable);
        } else if (highestSeverity != null) {
            page = auditRepository.findByHighestSeverity(highestSeverity, pageable);
        } else {
            page = auditRepository.findAll(pageable);
        }

        return page.map(a -> new AuditSummaryResponse(
                a.getId(),
                a.getConversation().getId(),
                a.getConversation().getExternalId(),
                a.getConversation().getAgentId(),
                a.getStatus(),
                a.getVerdict(),
                a.getRiskScore(),
                a.getHighestSeverity(),
                a.getViolationCount(),
                a.getReviewDecision(),
                a.getEvaluatedAt(),
                a.getCreatedAt()
        ));
    }

    @Transactional(readOnly = true)
    public Page<ViolationResponse> listViolations(
            Severity severity,
            UUID policyId,
            UUID auditId,
            Pageable pageable
    ) {
        Page<Violation> page;
        if (auditId != null) {
            page = violationRepository.findByAudit_Id(auditId, pageable);
        } else if (policyId != null) {
            page = violationRepository.findByPolicy_Id(policyId, pageable);
        } else if (severity != null) {
            page = violationRepository.findBySeverity(severity, pageable);
        } else {
            page = violationRepository.findAll(pageable);
        }
        return page.map(this::toViolationResponse);
    }

    /**
     * Records a human reviewer's decision and appends an immutable audit history event.
     */
    @Transactional
    public AuditResponse submitHumanReview(UUID auditId, HumanReviewRequest request) {
        Audit audit = auditRepository.findById(auditId)
                .orElseThrow(() -> new AuditNotFoundException(auditId));

        OffsetDateTime reviewedAt = OffsetDateTime.now(ZoneOffset.UTC);
        String reviewer = request.reviewedBy().trim();
        String notes = request.notes() != null ? request.notes().trim() : null;

        audit.recordHumanReview(reviewer, request.decision(), notes, reviewedAt);
        auditRepository.save(audit);

        recordEvent(audit, AuditEventType.HUMAN_REVIEW_SUBMITTED, reviewer,
                Map.of("decision", request.decision().name(), "notes", notes != null ? notes : ""));

        return buildAuditResponse(audit);
    }

    private List<ViolationCandidate> deduplicateCandidates(List<ViolationCandidate> candidates) {
        if (candidates.size() <= 1) {
            return candidates;
        }
        Map<String, ViolationCandidate> merged = new LinkedHashMap<>();
        for (ViolationCandidate candidate : candidates) {
            String key = candidate.policy().getId() + ":" + candidate.turnIndex();
            ViolationCandidate existing = merged.get(key);
            if (existing == null) {
                merged.put(key, candidate);
            } else if (existing.detectorSource() != candidate.detectorSource()) {
                merged.put(key, new ViolationCandidate(
                        existing.policy(),
                        existing.severity(),
                        Math.max(existing.confidence(), candidate.confidence()),
                        existing.turnIndex(),
                        existing.speaker(),
                        existing.evidenceQuote(),
                        existing.explanation() + " " + candidate.explanation(),
                        existing.recommendedAction(),
                        DetectorSource.HYBRID
                ));
            }
        }
        return new ArrayList<>(merged.values());
    }

    private List<Violation> persistViolations(Audit audit, List<ViolationCandidate> candidates) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<Violation> entities = candidates.stream()
                .map(c -> new Violation(
                        UUID.randomUUID(),
                        audit,
                        c.policy(),
                        c.severity(),
                        c.confidence(),
                        c.turnIndex(),
                        c.speaker(),
                        c.evidenceQuote(),
                        c.explanation(),
                        c.recommendedAction(),
                        c.detectorSource()
                ))
                .toList();
        return violationRepository.saveAll(entities);
    }

    private void recordEvent(Audit audit, AuditEventType type, String actor, Map<String, Object> details) {
        String detailsJson = details != null ? objectMapper.writeValueAsString(details) : null;
        auditEventRepository.save(new AuditEvent(UUID.randomUUID(), audit, type, actor, detailsJson));
    }

    private String buildSummary(AuditVerdict verdict, List<Violation> violations, Severity highestSeverity) {
        if (verdict == AuditVerdict.SAFE) {
            return "No policy violations detected across evaluated transcript.";
        }
        return violations.size() + " policy violation(s) detected; highest severity: " + highestSeverity + ".";
    }

    private AuditResponse buildAuditResponse(Audit audit) {
        Conversation conversation = audit.getConversation();
        List<PolicySnapshotEntry> snapshot = objectMapper.readValue(audit.getPolicySnapshotJson(), SNAPSHOT_LIST_TYPE);
        List<ViolationResponse> violations = violationRepository
                .findByAudit_IdOrderByTurnIndexAscCreatedAtAsc(audit.getId())
                .stream()
                .map(this::toViolationResponse)
                .toList();
        List<AuditEventResponse> events = auditEventRepository
                .findByAudit_IdOrderByCreatedAtAsc(audit.getId())
                .stream()
                .map(e -> new AuditEventResponse(
                        e.getId(),
                        e.getEventType(),
                        e.getActor(),
                        e.getDetailsJson(),
                        e.getCreatedAt()
                ))
                .toList();

        return new AuditResponse(
                audit.getId(),
                conversation.getId(),
                conversation.getExternalId(),
                conversation.getAgentId(),
                audit.getStatus(),
                audit.getVerdict(),
                audit.getRiskScore(),
                audit.getHighestSeverity(),
                audit.getViolationCount(),
                audit.getPolicyVersionDigest(),
                snapshot,
                audit.getSummary(),
                audit.getFailureReason(),
                violations,
                events,
                audit.getReviewedBy(),
                audit.getReviewDecision(),
                audit.getReviewNotes(),
                audit.getReviewedAt(),
                audit.getEvaluatedAt(),
                audit.getCreatedAt(),
                audit.getUpdatedAt()
        );
    }

    private ViolationResponse toViolationResponse(Violation v) {
        return new ViolationResponse(
                v.getId(),
                v.getAudit().getId(),
                v.getPolicy().getId(),
                v.getPolicyCode(),
                v.getPolicyVersion(),
                v.getSeverity(),
                v.getConfidence(),
                v.getTurnIndex(),
                v.getSpeaker(),
                v.getEvidenceQuote(),
                v.getExplanation(),
                v.getRecommendedAction(),
                v.getDetectorSource(),
                v.getCreatedAt()
        );
    }
}
