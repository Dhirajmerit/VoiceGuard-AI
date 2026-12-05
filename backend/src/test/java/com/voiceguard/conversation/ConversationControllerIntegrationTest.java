package com.voiceguard.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConversationControllerIntegrationTest {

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
    void setUp() {
        auditEventRepository.deleteAll();
        violationRepository.deleteAll();
        auditRepository.deleteAll();
        auditJobRepository.deleteAll();
        conversationRepository.deleteAll();
    }

    @Test
    void shouldIngestAndRetrieveConversation() throws Exception {
        String payload = """
                {
                  "externalId": "call-2026-0001",
                  "agentId": "loan-voice-agent-01",
                  "customerId": "cust-masked-8821",
                  "channel": "voice",
                  "callStartedAt": "2026-12-05T10:00:00Z",
                  "callEndedAt": "2026-12-05T10:02:15Z",
                  "turns": [
                    {
                      "speaker": "CUSTOMER",
                      "text": "Will my personal loan be approved today?",
                      "timestampMs": 1200
                    },
                    {
                      "speaker": "AGENT",
                      "text": "Yes, your loan approval is guaranteed.",
                      "timestampMs": 3500
                    }
                  ],
                  "metadata": {
                    "region": "IN-WEST",
                    "language": "en-IN"
                  }
                }
                """;

        MvcResult createResult = mockMvc.perform(post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.externalId").value("call-2026-0001"))
                .andExpect(jsonPath("$.agentId").value("loan-voice-agent-01"))
                .andExpect(jsonPath("$.channel").value("VOICE"))
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.turnCount").value(2))
                .andExpect(jsonPath("$.turns[0].turnIndex").value(0))
                .andExpect(jsonPath("$.turns[1].turnIndex").value(1))
                .andExpect(jsonPath("$.turns[1].speaker").value("AGENT"))
                .andExpect(jsonPath("$.metadata.region").value("IN-WEST"))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        UUID id = UUID.fromString(createdJson.get("id").asString());
        assertThat(createdJson.get("transcriptHash").asString()).hasSize(64);

        mockMvc.perform(get("/api/v1/conversations/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.externalId").value("call-2026-0001"))
                .andExpect(jsonPath("$.turns[1].text").value("Yes, your loan approval is guaranteed."));
    }

    @Test
    void shouldRejectDuplicateExternalIdEnforcingInv01() throws Exception {
        String payload = """
                {
                  "externalId": "call-dup-9001",
                  "agentId": "loan-voice-agent-01",
                  "turns": [
                    {
                      "speaker": "CUSTOMER",
                      "text": "Hi, checking loan status."
                    }
                  ]
                }
                """;

        MvcResult first = mockMvc.perform(post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        String firstId = objectMapper.readTree(first.getResponse().getContentAsString())
                .get("id").asString();

        mockMvc.perform(post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("DUPLICATE_CONVERSATION"))
                .andExpect(jsonPath("$.details.externalId").value("call-dup-9001"))
                .andExpect(jsonPath("$.details.existingConversationId").value(firstId));

        assertThat(conversationRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldRejectInvalidPayloadWithValidationDetails() throws Exception {
        String invalidPayload = """
                {
                  "externalId": " ",
                  "agentId": "loan-voice-agent-01",
                  "turns": []
                }
                """;

        mockMvc.perform(post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.externalId").exists())
                .andExpect(jsonPath("$.details.turns").exists());
    }

    @Test
    void shouldRejectCallEndedBeforeCallStarted() throws Exception {
        String payload = """
                {
                  "externalId": "call-bad-time-01",
                  "agentId": "loan-voice-agent-01",
                  "callStartedAt": "2026-12-05T10:05:00Z",
                  "callEndedAt": "2026-12-05T10:00:00Z",
                  "turns": [
                    {
                      "speaker": "AGENT",
                      "text": "Hello, how can I help?"
                    }
                  ]
                }
                """;

        mockMvc.perform(post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void shouldReturn404ForUnknownConversationId() throws Exception {
        mockMvc.perform(get("/api/v1/conversations/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("CONVERSATION_NOT_FOUND"));
    }

    @Test
    void shouldFilterConversationsByStatusAndAgentId() throws Exception {
        String conv1 = """
                {
                  "externalId": "call-filter-1",
                  "agentId": "agent-alpha",
                  "turns": [{"speaker": "CUSTOMER", "text": "Hello"}]
                }
                """;
        String conv2 = """
                {
                  "externalId": "call-filter-2",
                  "agentId": "agent-beta",
                  "turns": [{"speaker": "CUSTOMER", "text": "Hi"}]
                }
                """;

        mockMvc.perform(post("/api/v1/conversations").contentType(MediaType.APPLICATION_JSON).content(conv1))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/conversations").contentType(MediaType.APPLICATION_JSON).content(conv2))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/conversations")
                        .param("agentId", "agent-alpha")
                        .param("status", "RECEIVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].externalId").value("call-filter-1"));
    }
}
