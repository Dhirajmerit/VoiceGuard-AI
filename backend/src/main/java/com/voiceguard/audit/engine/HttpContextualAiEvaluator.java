package com.voiceguard.audit.engine;

import com.voiceguard.audit.model.DetectorSource;
import com.voiceguard.conversation.model.ConversationTurn;
import com.voiceguard.conversation.model.SpeakerRole;
import com.voiceguard.policy.model.Policy;
import com.voiceguard.policy.model.Severity;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * HTTP client delegating multi-turn contextual safety evaluation to the Python ai-engine service.
 * Fails closed via {@link AiEvaluationException} so INV-05 prevents silent SAFE verdicts.
 */
@Component
@ConditionalOnProperty(name = "voiceguard.ai-engine.enabled", havingValue = "true")
public class HttpContextualAiEvaluator implements ContextualAiEvaluator {

    private final AiEngineProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public HttpContextualAiEvaluator(AiEngineProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(properties.effectiveConnectTimeoutMs()))
                .build();
    }

    @Override
    public List<ViolationCandidate> evaluate(
            UUID conversationId,
            List<ConversationTurn> turns,
            List<Policy> policies
    ) {
        Map<UUID, Policy> policyById = policies.stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));

        List<PolicyPayload> policyPayloads = policies.stream()
                .map(p -> new PolicyPayload(
                        p.getId(),
                        p.getPolicyCode(),
                        p.getVersion(),
                        p.getName(),
                        p.getDescription(),
                        p.getSeverity(),
                        p.getRecommendedAction()
                ))
                .toList();

        EvaluateRequest requestPayload = new EvaluateRequest(conversationId, turns, policyPayloads);
        String bodyJson = objectMapper.writeValueAsString(requestPayload);

        String endpoint = normalizeBaseUrl(properties.baseUrl()) + "/evaluate";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofMillis(properties.effectiveReadTimeoutMs()))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(bodyJson, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AiEvaluationException("Interrupted while calling AI evaluation engine", ex);
        } catch (IOException ex) {
            throw new AiEvaluationException("Failed to reach AI evaluation engine at " + endpoint, ex);
        }

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new AiEvaluationException(
                    "AI evaluation engine returned HTTP " + response.statusCode() + ": " + response.body()
            );
        }

        EvaluateResponse parsed;
        try {
            parsed = objectMapper.readValue(response.body(), EvaluateResponse.class);
        } catch (Exception ex) {
            throw new AiEvaluationException("AI evaluation engine returned malformed JSON", ex);
        }

        if (parsed == null || parsed.findings() == null) {
            throw new AiEvaluationException("AI evaluation engine returned empty response payload");
        }

        List<ViolationCandidate> candidates = new ArrayList<>(parsed.findings().size());
        for (ContextualFinding finding : parsed.findings()) {
            Policy policy = policyById.get(finding.policyId());
            if (policy == null) {
                throw new AiEvaluationException(
                        "AI evaluation engine referenced unknown policyId: " + finding.policyId()
                );
            }
            if (finding.evidenceQuote() == null || finding.evidenceQuote().isBlank()) {
                throw new AiEvaluationException("AI evaluation finding missing evidenceQuote (INV-04)");
            }
            candidates.add(new ViolationCandidate(
                    policy,
                    finding.severity() != null ? finding.severity() : policy.getSeverity(),
                    finding.confidence(),
                    finding.turnIndex(),
                    finding.speaker(),
                    finding.evidenceQuote(),
                    finding.explanation(),
                    finding.recommendedAction() != null ? finding.recommendedAction() : policy.getRecommendedAction(),
                    DetectorSource.AI_EVALUATOR
            ));
        }
        return candidates;
    }

    private String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new AiEvaluationException("voiceguard.ai-engine.base-url must not be blank");
        }
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    record PolicyPayload(
            UUID id,
            String policyCode,
            int version,
            String name,
            String description,
            Severity severity,
            String recommendedAction
    ) {
    }

    record EvaluateRequest(
            UUID conversationId,
            List<ConversationTurn> turns,
            List<PolicyPayload> policies
    ) {
    }

    record ContextualFinding(
            UUID policyId,
            String policyCode,
            int policyVersion,
            Severity severity,
            double confidence,
            int turnIndex,
            SpeakerRole speaker,
            String evidenceQuote,
            String explanation,
            String recommendedAction
    ) {
    }

    record EvaluateResponse(
            UUID conversationId,
            String evaluatorMode,
            double latencyMs,
            List<ContextualFinding> findings
    ) {
    }
}
