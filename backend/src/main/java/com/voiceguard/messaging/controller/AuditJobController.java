package com.voiceguard.messaging.controller;

import com.voiceguard.messaging.dto.AuditJobResponse;
import com.voiceguard.messaging.model.AuditJobStatus;
import com.voiceguard.messaging.service.AuditJobService;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for inspecting asynchronous audit jobs and recovering dead-lettered jobs (INV-07).
 */
@RestController
@RequestMapping("/api/v1")
public class AuditJobController {

    private final AuditJobService auditJobService;

    public AuditJobController(AuditJobService auditJobService) {
        this.auditJobService = auditJobService;
    }

    @PostMapping("/conversations/{conversationId}/enqueue")
    public ResponseEntity<AuditJobResponse> enqueueConversation(@PathVariable UUID conversationId) {
        return ResponseEntity.accepted().body(auditJobService.enqueueConversation(conversationId));
    }

    @GetMapping("/conversations/{conversationId}/job")
    public ResponseEntity<AuditJobResponse> getJobByConversation(@PathVariable UUID conversationId) {
        return ResponseEntity.ok(auditJobService.getJobByConversation(conversationId));
    }

    @GetMapping("/jobs")
    public ResponseEntity<Page<AuditJobResponse>> listJobs(
            @RequestParam(required = false) AuditJobStatus status,
            @PageableDefault(size = 20, sort = "queuedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(auditJobService.listJobs(status, pageable));
    }

    @GetMapping("/jobs/{id}")
    public ResponseEntity<AuditJobResponse> getJob(@PathVariable UUID id) {
        return ResponseEntity.ok(auditJobService.getJob(id));
    }

    @PostMapping("/jobs/{id}/retry")
    public ResponseEntity<AuditJobResponse> retryJob(@PathVariable UUID id) {
        return ResponseEntity.accepted().body(auditJobService.retryJob(id));
    }

    @PostMapping("/jobs/retry-dead-lettered")
    public ResponseEntity<List<AuditJobResponse>> retryDeadLetteredJobs() {
        return ResponseEntity.accepted().body(auditJobService.retryDeadLetteredJobs());
    }
}
