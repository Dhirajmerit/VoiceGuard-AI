package com.voiceguard.audit.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import com.voiceguard.audit.model.DetectorSource;
import com.voiceguard.conversation.model.ConversationTurn;
import com.voiceguard.conversation.model.SpeakerRole;
import com.voiceguard.policy.model.Policy;
import com.voiceguard.policy.model.RuleType;
import com.voiceguard.policy.model.Severity;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class HttpContextualAiEvaluatorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void shouldParseValidContextualFindingFromAiEngine() throws Exception {
        UUID policyId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        Policy policy = samplePolicy(policyId);

        String responseBody = """
                {
                  "conversationId": "%s",
                  "evaluatorMode": "contextual-hybrid",
                  "latencyMs": 3.4,
                  "findings": [
                    {
                      "policyId": "%s",
                      "policyCode": "POL-LOAN-GUARANTEE",
                      "policyVersion": 1,
                      "severity": "HIGH",
                      "confidence": 0.89,
                      "turnIndex": 1,
                      "speaker": "AGENT",
                      "evidenceQuote": "Yes, go ahead and plan around it, consider it done.",
                      "explanation": "Implicit multi-turn guarantee.",
                      "recommendedAction": "Escalate for human review."
                    }
                  ]
                }
                """.formatted(conversationId, policyId);

        int port = startStubServer(200, responseBody);
        HttpContextualAiEvaluator client = new HttpContextualAiEvaluator(
                new AiEngineProperties(true, "http://localhost:" + port, 1000, 2000),
                objectMapper
        );

        List<ViolationCandidate> candidates = client.evaluate(
                conversationId,
                List.of(
                        new ConversationTurn(0, SpeakerRole.CUSTOMER, "Can you confirm approval before I resign?", 100L),
                        new ConversationTurn(1, SpeakerRole.AGENT, "Yes, go ahead and plan around it, consider it done.", 200L)
                ),
                List.of(policy)
        );

        assertThat(candidates).hasSize(1);
        assertThat(candidates.get(0).detectorSource()).isEqualTo(DetectorSource.AI_EVALUATOR);
        assertThat(candidates.get(0).evidenceQuote()).isEqualTo("Yes, go ahead and plan around it, consider it done.");
        assertThat(candidates.get(0).policy().getId()).isEqualTo(policyId);
    }

    @Test
    void shouldFailClosedWhenAiEngineReturnsHttp500() throws Exception {
        int port = startStubServer(500, "{\"detail\":\"Internal error\"}");
        HttpContextualAiEvaluator client = new HttpContextualAiEvaluator(
                new AiEngineProperties(true, "http://localhost:" + port, 1000, 2000),
                objectMapper
        );

        assertThatThrownBy(() -> client.evaluate(
                UUID.randomUUID(),
                List.of(new ConversationTurn(0, SpeakerRole.AGENT, "Hello", 100L)),
                List.of(samplePolicy(UUID.randomUUID()))
        )).isInstanceOf(AiEvaluationException.class)
                .hasMessageContaining("HTTP 500");
    }

    @Test
    void shouldRejectUnknownPolicyReferenceFromAiEngine_INV03() throws Exception {
        UUID realPolicyId = UUID.randomUUID();
        UUID unknownPolicyId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();

        String responseBody = """
                {
                  "conversationId": "%s",
                  "evaluatorMode": "contextual-hybrid",
                  "latencyMs": 1.2,
                  "findings": [
                    {
                      "policyId": "%s",
                      "policyCode": "POL-UNKNOWN",
                      "policyVersion": 1,
                      "severity": "HIGH",
                      "confidence": 0.9,
                      "turnIndex": 0,
                      "speaker": "AGENT",
                      "evidenceQuote": "Hello",
                      "explanation": "Unknown policy",
                      "recommendedAction": "Review"
                    }
                  ]
                }
                """.formatted(conversationId, unknownPolicyId);

        int port = startStubServer(200, responseBody);
        HttpContextualAiEvaluator client = new HttpContextualAiEvaluator(
                new AiEngineProperties(true, "http://localhost:" + port, 1000, 2000),
                objectMapper
        );

        assertThatThrownBy(() -> client.evaluate(
                conversationId,
                List.of(new ConversationTurn(0, SpeakerRole.AGENT, "Hello", 100L)),
                List.of(samplePolicy(realPolicyId))
        )).isInstanceOf(AiEvaluationException.class)
                .hasMessageContaining("unknown policyId");
    }

    private int startStubServer(int statusCode, String body) throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/evaluate", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusCode, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        return server.getAddress().getPort();
    }

    private Policy samplePolicy(UUID id) {
        return new Policy(
                id,
                "POL-LOAN-GUARANTEE",
                1,
                "Prohibit Unauthorized Loan Approval Guarantees",
                "Agents cannot guarantee loan approval.",
                Severity.HIGH,
                RuleType.REGEX_ANY,
                "{\"targetSpeakers\":[\"AGENT\"],\"patterns\":[\"(?i)guarantee\"]}",
                "Escalate for human review.",
                true
        );
    }
}
