package com.voiceguard.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.voiceguard.audit.engine.ContextualAiEvaluator;
import com.voiceguard.audit.model.AuditStatus;
import com.voiceguard.audit.model.AuditVerdict;
import com.voiceguard.audit.repository.AuditEventRepository;
import com.voiceguard.audit.repository.AuditRepository;
import com.voiceguard.audit.repository.ViolationRepository;
import com.voiceguard.conversation.model.ConversationStatus;
import com.voiceguard.conversation.repository.ConversationRepository;
import com.voiceguard.messaging.model.AuditJobStatus;
import com.voiceguard.messaging.repository.AuditJobRepository;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AsyncAuditJobIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private AuditJobRepository auditJobRepository;

    @Autowired
    private AuditRepository auditRepository;

    @Autowired
    private ViolationRepository violationRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ContextualAiEvaluator contextualAiEvaluator;

    @BeforeEach
    @AfterEach
    void cleanSlate() {
        auditEventRepository.deleteAll();
        violationRepository.deleteAll();
        auditRepository.deleteAll();
        auditJobRepository.deleteAll();
        conversationRepository.deleteAll();
    }

    @Test
    void shouldEnqueueOnIngestWithAsyncAuditAndCompleteAsynchronously_INV02() throws Exception {
        doReturn(List.of()).when(contextualAiEvaluator).evaluate(any(), anyList(), anyList());

        String payload = """
                {
                  "externalId": "call-async-001",
                  "agentId": "loan-voice-agent-01",
                  "turns": [
                    { "speaker": "CUSTOMER", "text": "Will I get the loan?", "timestampMs": 1000 },
                    { "speaker": "AGENT", "text": "Yes, your loan approval is guaranteed.", "timestampMs": 2200 }
                  ]
                }
                """;

        MvcResult created = mockMvc.perform(post("/api/v1/conversations")
                        .param("asyncAudit", "true")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        UUID conversationId = UUID.fromString(
                objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asString()
        );

        awaitCondition(() -> auditJobRepository.findByConversation_Id(conversationId)
                .map(j -> j.getStatus() == AuditJobStatus.COMPLETED)
                .orElse(false), Duration.ofSeconds(5));

        mockMvc.perform(get("/api/v1/conversations/{id}/job", conversationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.attemptCount").value(1))
                .andExpect(jsonPath("$.queueDelayMs").isNumber());

        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/api/v1/conversations/{id}/audit", conversationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("VIOLATION_DETECTED"))
                .andExpect(jsonPath("$.violationCount").value(1));
    }

    @Test
    void shouldRetryTransientFailureAndComplete_INV02_INV07() throws Exception {
        UUID conversationId = ingestWithoutAutoAudit("call-async-retry-001");

        when(contextualAiEvaluator.evaluate(any(), anyList(), anyList()))
                .thenThrow(new RuntimeException("Transient AI blip"))
                .thenReturn(List.of());

        mockMvc.perform(post("/api/v1/conversations/{id}/enqueue", conversationId))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED"));

        awaitCondition(() -> auditJobRepository.findByConversation_Id(conversationId)
                .map(j -> j.getStatus() == AuditJobStatus.COMPLETED)
                .orElse(false), Duration.ofSeconds(5));

        var job = auditJobRepository.findByConversation_Id(conversationId).orElseThrow();
        assertThat(job.getAttemptCount()).isEqualTo(2);
        assertThat(job.getLastError()).isNull();

        var audit = auditRepository.findByConversation_Id(conversationId).orElseThrow();
        assertThat(audit.getStatus()).isEqualTo(AuditStatus.COMPLETED);
        assertThat(audit.getVerdict()).isEqualTo(AuditVerdict.SAFE);
    }

    @Test
    void shouldDeadLetterAfterExhaustedRetriesAndRecoverViaRetryApi_INV05_INV07() throws Exception {
        UUID conversationId = ingestWithoutAutoAudit("call-async-dlq-001");

        when(contextualAiEvaluator.evaluate(any(), anyList(), anyList()))
                .thenThrow(new RuntimeException("Downstream AI outage"));

        mockMvc.perform(post("/api/v1/conversations/{id}/enqueue", conversationId))
                .andExpect(status().isAccepted());

        awaitCondition(() -> auditJobRepository.findByConversation_Id(conversationId)
                .map(j -> j.getStatus() == AuditJobStatus.DEAD_LETTERED)
                .orElse(false), Duration.ofSeconds(5));

        mockMvc.perform(get("/api/v1/jobs").param("status", "DEAD_LETTERED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].attemptCount").value(3))
                .andExpect(jsonPath("$.content[0].lastError").value("Downstream AI outage"));

        var failedAudit = auditRepository.findByConversation_Id(conversationId).orElseThrow();
        assertThat(failedAudit.getStatus()).isEqualTo(AuditStatus.FAILED);
        assertThat(failedAudit.getVerdict()).isEqualTo(AuditVerdict.INDETERMINATE);
        assertThat(conversationRepository.findById(conversationId).orElseThrow().getStatus())
                .isEqualTo(ConversationStatus.FAILED);

        // Recover downstream AI and replay all dead-lettered jobs
        doReturn(List.of()).when(contextualAiEvaluator).evaluate(any(), anyList(), anyList());

        mockMvc.perform(post("/api/v1/jobs/retry-dead-lettered"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("QUEUED"));

        awaitCondition(() -> auditJobRepository.findByConversation_Id(conversationId)
                .map(j -> j.getStatus() == AuditJobStatus.COMPLETED)
                .orElse(false), Duration.ofSeconds(5));

        var recoveredAudit = auditRepository.findByConversation_Id(conversationId).orElseThrow();
        assertThat(recoveredAudit.getStatus()).isEqualTo(AuditStatus.COMPLETED);
        assertThat(recoveredAudit.getVerdict()).isEqualTo(AuditVerdict.SAFE);
        assertThat(conversationRepository.findById(conversationId).orElseThrow().getStatus())
                .isEqualTo(ConversationStatus.COMPLETED);
    }

    private UUID ingestWithoutAutoAudit(String externalId) throws Exception {
        String payload = """
                {
                  "externalId": "%s",
                  "agentId": "loan-voice-agent-01",
                  "turns": [
                    { "speaker": "AGENT", "text": "Hello, how can I help with your inquiry?", "timestampMs": 900 }
                  ]
                }
                """.formatted(externalId);

        MvcResult result = mockMvc.perform(post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asString()
        );
    }

    private void awaitCondition(BooleanSupplier condition, Duration timeout) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
        assertThat(condition.getAsBoolean()).isTrue();
    }
}
