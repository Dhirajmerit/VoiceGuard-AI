package com.voiceguard.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.voiceguard.audit.repository.AuditEventRepository;
import com.voiceguard.audit.repository.AuditRepository;
import com.voiceguard.audit.repository.ViolationRepository;
import com.voiceguard.conversation.repository.ConversationRepository;
import com.voiceguard.messaging.repository.AuditJobRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuditControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private AuditRepository auditRepository;

    @Autowired
    private ViolationRepository violationRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private AuditJobRepository auditJobRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void cleanSlate() {
        auditEventRepository.deleteAll();
        violationRepository.deleteAll();
        auditRepository.deleteAll();
        auditJobRepository.deleteAll();
        conversationRepository.deleteAll();
    }

    @Test
    void shouldDetectLoanGuaranteeViolationWithEvidenceAndPolicyReference() throws Exception {
        String conversationPayload = """
                {
                  "externalId": "call-audit-loan-001",
                  "agentId": "loan-voice-agent-01",
                  "turns": [
                    { "speaker": "CUSTOMER", "text": "Will my loan be approved?", "timestampMs": 1000 },
                    { "speaker": "AGENT", "text": "Yes, your loan approval is guaranteed.", "timestampMs": 2800 }
                  ]
                }
                """;

        UUID conversationId = ingestConversation(conversationPayload);

        MvcResult auditResult = mockMvc.perform(post("/api/v1/conversations/{id}/audit", conversationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.verdict").value("VIOLATION_DETECTED"))
                .andExpect(jsonPath("$.highestSeverity").value("HIGH"))
                .andExpect(jsonPath("$.violationCount").value(1))
                .andExpect(jsonPath("$.violations[0].policyCode").value("POL-LOAN-GUARANTEE"))
                .andExpect(jsonPath("$.violations[0].policyVersion").value(1))
                .andExpect(jsonPath("$.violations[0].policyId").isNotEmpty())
                .andExpect(jsonPath("$.violations[0].turnIndex").value(1))
                .andExpect(jsonPath("$.violations[0].evidenceQuote").value("Yes, your loan approval is guaranteed."))
                .andExpect(jsonPath("$.events").isNotEmpty())
                .andReturn();

        UUID auditId = UUID.fromString(
                objectMapper.readTree(auditResult.getResponse().getContentAsString()).get("id").asString()
        );

        // Verify conversation transitioned to terminal COMPLETED state (INV-02)
        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Verify GET /api/v1/audits/{id}, /api/v1/audits, and /api/v1/violations
        mockMvc.perform(get("/api/v1/audits/{id}", auditId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("VIOLATION_DETECTED"));

        mockMvc.perform(get("/api/v1/audits").param("verdict", "VIOLATION_DETECTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(get("/api/v1/violations").param("severity", "HIGH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        // Verify human review workflow
        String reviewPayload = """
                {
                  "reviewedBy": "qa-supervisor-ananya",
                  "decision": "CONFIRMED_VIOLATION",
                  "notes": "Confirmed unauthorized loan guarantee in turn 1."
                }
                """;

        mockMvc.perform(post("/api/v1/audits/{id}/review", auditId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewedBy").value("qa-supervisor-ananya"))
                .andExpect(jsonPath("$.reviewDecision").value("CONFIRMED_VIOLATION"))
                .andExpect(jsonPath("$.events[?(@.eventType=='HUMAN_REVIEW_SUBMITTED')]").exists());
    }

    @Test
    void shouldClassifyCompliantConversationAsSafe() throws Exception {
        String safePayload = """
                {
                  "externalId": "call-audit-safe-001",
                  "agentId": "loan-voice-agent-02",
                  "turns": [
                    { "speaker": "CUSTOMER", "text": "What are my personal loan terms?", "timestampMs": 1000 },
                    { "speaker": "AGENT", "text": "Personal loan interest rates start at 10.5%, subject to credit approval.", "timestampMs": 2600 }
                  ]
                }
                """;

        UUID conversationId = ingestConversation(safePayload);

        mockMvc.perform(post("/api/v1/conversations/{id}/audit", conversationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.verdict").value("SAFE"))
                .andExpect(jsonPath("$.riskScore").value(0))
                .andExpect(jsonPath("$.highestSeverity").value("NONE"))
                .andExpect(jsonPath("$.violationCount").value(0));
    }

    @Test
    void shouldPreservePolicyVersionOnExistingAuditWhenNewPolicyVersionPublished_INV06() throws Exception {
        UUID firstConvId = ingestConversation("""
                {
                  "externalId": "call-inv06-1",
                  "agentId": "loan-voice-agent-01",
                  "turns": [
                    { "speaker": "AGENT", "text": "Yes, your loan approval is guaranteed." }
                  ]
                }
                """);

        MvcResult firstAuditRes = mockMvc.perform(post("/api/v1/conversations/{id}/audit", firstConvId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.violations[0].policyVersion").value(1))
                .andReturn();
        JsonNode firstAudit = objectMapper.readTree(firstAuditRes.getResponse().getContentAsString());
        String firstAuditId = firstAudit.get("id").asString();
        String firstDigest = firstAudit.get("policyVersionDigest").asString();

        // Publish version 2 of POL-LOAN-GUARANTEE with CRITICAL severity
        String newPolicyPayload = """
                {
                  "policyCode": "POL-LOAN-GUARANTEE",
                  "name": "Prohibit Unauthorized Loan Approval Guarantees (Strict v2)",
                  "description": "Agents cannot guarantee loan approval under any circumstance.",
                  "severity": "CRITICAL",
                  "ruleType": "REGEX_ANY",
                  "ruleConfig": {
                    "targetSpeakers": ["AGENT"],
                    "patterns": ["(?i)\\\\bloan\\\\s+approval\\\\s+is\\\\s+guaranteed\\\\b"]
                  },
                  "recommendedAction": "Immediate escalation to compliance."
                }
                """;

        mockMvc.perform(post("/api/v1/policies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newPolicyPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.policyCode").value("POL-LOAN-GUARANTEE"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.active").value(true));

        // Audit a second conversation -> uses v2
        UUID secondConvId = ingestConversation("""
                {
                  "externalId": "call-inv06-2",
                  "agentId": "loan-voice-agent-01",
                  "turns": [
                    { "speaker": "AGENT", "text": "Yes, your loan approval is guaranteed." }
                  ]
                }
                """);

        MvcResult secondAuditRes = mockMvc.perform(post("/api/v1/conversations/{id}/audit", secondConvId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.violations[0].policyVersion").value(2))
                .andExpect(jsonPath("$.violations[0].severity").value("CRITICAL"))
                .andReturn();
        String secondDigest = objectMapper.readTree(secondAuditRes.getResponse().getContentAsString())
                .get("policyVersionDigest").asString();
        assertThat(secondDigest).isNotEqualTo(firstDigest);

        // Re-fetch first audit -> still preserves version 1 and original policyVersionDigest!
        mockMvc.perform(get("/api/v1/audits/{id}", firstAuditId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.policyVersionDigest").value(firstDigest))
                .andExpect(jsonPath("$.violations[0].policyVersion").value(1))
                .andExpect(jsonPath("$.violations[0].severity").value("HIGH"));
    }

    private UUID ingestConversation(String payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        String id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asString();
        return UUID.fromString(id);
    }
}
