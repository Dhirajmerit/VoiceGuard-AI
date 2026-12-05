package com.voiceguard.conversation.controller;

import com.voiceguard.conversation.dto.ConversationResponse;
import com.voiceguard.conversation.dto.ConversationSummaryResponse;
import com.voiceguard.conversation.dto.SubmitConversationRequest;
import com.voiceguard.conversation.model.ConversationStatus;
import com.voiceguard.conversation.service.ConversationService;
import com.voiceguard.messaging.service.AuditJobService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST API for ingesting and querying voice-agent conversations.
 */
@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationController {

    private final ConversationService conversationService;
    private final AuditJobService auditJobService;
    private final boolean autoEnqueueDefault;

    public ConversationController(
            ConversationService conversationService,
            AuditJobService auditJobService,
            @Value("${voiceguard.audit.auto-enqueue:true}") boolean autoEnqueueDefault
    ) {
        this.conversationService = conversationService;
        this.auditJobService = auditJobService;
        this.autoEnqueueDefault = autoEnqueueDefault;
    }

    @PostMapping
    public ResponseEntity<ConversationResponse> submitConversation(
            @Valid @RequestBody SubmitConversationRequest request,
            @RequestParam(required = false) Boolean asyncAudit
    ) {
        ConversationResponse created = conversationService.submitConversation(request);
        boolean shouldEnqueue = asyncAudit != null ? asyncAudit : autoEnqueueDefault;
        if (shouldEnqueue) {
            auditJobService.enqueueConversation(created.id());
            created = conversationService.getConversation(created.id());
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ConversationResponse> getConversation(@PathVariable UUID id) {
        return ResponseEntity.ok(conversationService.getConversation(id));
    }

    @GetMapping
    public ResponseEntity<Page<ConversationSummaryResponse>> listConversations(
            @RequestParam(required = false) ConversationStatus status,
            @RequestParam(required = false) String agentId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(conversationService.listConversations(status, agentId, pageable));
    }
}
