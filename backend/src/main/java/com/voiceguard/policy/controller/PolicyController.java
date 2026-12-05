package com.voiceguard.policy.controller;

import com.voiceguard.policy.dto.CreatePolicyRequest;
import com.voiceguard.policy.dto.PolicyResponse;
import com.voiceguard.policy.service.PolicyService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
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
 * REST API for managing versioned safety policies.
 */
@RestController
@RequestMapping("/api/v1/policies")
public class PolicyController {

    private final PolicyService policyService;

    public PolicyController(PolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    public ResponseEntity<List<PolicyResponse>> listPolicies(
            @RequestParam(defaultValue = "false") boolean activeOnly
    ) {
        return ResponseEntity.ok(policyService.listPolicies(activeOnly));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PolicyResponse> getPolicy(@PathVariable UUID id) {
        return ResponseEntity.ok(policyService.getPolicy(id));
    }

    @PostMapping
    public ResponseEntity<PolicyResponse> createPolicyVersion(@Valid @RequestBody CreatePolicyRequest request) {
        PolicyResponse created = policyService.createPolicyVersion(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<PolicyResponse> deactivatePolicy(@PathVariable UUID id) {
        return ResponseEntity.ok(policyService.deactivatePolicy(id));
    }
}
