package com.voiceguard.audit.controller;

import com.voiceguard.audit.dto.AuditResponse;
import com.voiceguard.audit.dto.AuditSummaryResponse;
import com.voiceguard.audit.dto.HumanReviewRequest;
import com.voiceguard.audit.dto.ViolationResponse;
import com.voiceguard.audit.model.AuditStatus;
import com.voiceguard.audit.model.AuditVerdict;
import com.voiceguard.audit.service.AuditService;
import com.voiceguard.policy.model.Severity;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for executing conversation safety audits, querying reports/violations, and submitting reviews.
 */
@RestController
@RequestMapping("/api/v1")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @PostMapping("/conversations/{conversationId}/audit")
    public ResponseEntity<AuditResponse> evaluateConversation(@PathVariable UUID conversationId) {
        return ResponseEntity.ok(auditService.evaluateConversation(conversationId));
    }

    @GetMapping("/audits/{id}")
    public ResponseEntity<AuditResponse> getAudit(@PathVariable UUID id) {
        return ResponseEntity.ok(auditService.getAudit(id));
    }

    @GetMapping("/conversations/{conversationId}/audit")
    public ResponseEntity<AuditResponse> getAuditByConversation(@PathVariable UUID conversationId) {
        return ResponseEntity.ok(auditService.getAuditByConversationId(conversationId));
    }

    @GetMapping("/audits")
    public ResponseEntity<Page<AuditSummaryResponse>> listAudits(
            @RequestParam(required = false) AuditStatus status,
            @RequestParam(required = false) AuditVerdict verdict,
            @RequestParam(required = false) Severity highestSeverity,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(auditService.listAudits(status, verdict, highestSeverity, pageable));
    }

    @GetMapping("/violations")
    public ResponseEntity<Page<ViolationResponse>> listViolations(
            @RequestParam(required = false) Severity severity,
            @RequestParam(required = false) UUID policyId,
            @RequestParam(required = false) UUID auditId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(auditService.listViolations(severity, policyId, auditId, pageable));
    }

    @PostMapping("/audits/{id}/review")
    public ResponseEntity<AuditResponse> submitHumanReview(
            @PathVariable UUID id,
            @Valid @RequestBody HumanReviewRequest request
    ) {
        return ResponseEntity.ok(auditService.submitHumanReview(id, request));
    }
}
