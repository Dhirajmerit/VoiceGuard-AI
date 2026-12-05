package com.voiceguard.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.voiceguard.audit.dto.AuditResponse;
import com.voiceguard.audit.engine.ContextualAiEvaluator;
import com.voiceguard.audit.model.AuditEventType;
import com.voiceguard.audit.model.AuditStatus;
import com.voiceguard.audit.model.AuditVerdict;
import com.voiceguard.audit.repository.AuditEventRepository;
import com.voiceguard.audit.repository.AuditRepository;
import com.voiceguard.audit.repository.ViolationRepository;
import com.voiceguard.audit.service.AuditService;
import com.voiceguard.conversation.dto.SubmitConversationRequest;
import com.voiceguard.conversation.dto.TurnRequest;
import com.voiceguard.conversation.model.ConversationStatus;
import com.voiceguard.conversation.model.SpeakerRole;
import com.voiceguard.conversation.repository.ConversationRepository;
import com.voiceguard.conversation.service.ConversationService;
import com.voiceguard.messaging.repository.AuditJobRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class AuditFailSafeInvariantTest {

    @Autowired
    private ConversationService conversationService;

    @Autowired
    private AuditService auditService;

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

    @MockitoBean
    private ContextualAiEvaluator contextualAiEvaluator;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        auditEventRepository.deleteAll();
        violationRepository.deleteAll();
        auditRepository.deleteAll();
        auditJobRepository.deleteAll();
        conversationRepository.deleteAll();
    }

    @Test
    void aiFailureMustNeverClassifyConversationAsSafeAndMustBeRecoverable_INV05_INV07() {
        UUID conversationId = conversationService.submitConversation(new SubmitConversationRequest(
                "call-ai-fail-001",
                "loan-agent-01",
                null,
                "VOICE",
                null,
                null,
                List.of(new TurnRequest(0, SpeakerRole.AGENT, "Hello, how may I assist you today?", 500L)),
                null
        )).id();

        when(contextualAiEvaluator.evaluate(any(), anyList(), anyList()))
                .thenThrow(new RuntimeException("Python AI engine unreachable"));

        AuditResponse failedAudit = auditService.evaluateConversation(conversationId);

        assertThat(failedAudit.status()).isEqualTo(AuditStatus.FAILED);
        assertThat(failedAudit.verdict()).isEqualTo(AuditVerdict.INDETERMINATE);
        assertThat(failedAudit.verdict()).isNotEqualTo(AuditVerdict.SAFE);
        assertThat(failedAudit.failureReason()).contains("Python AI engine unreachable");
        assertThat(failedAudit.events())
                .extracting(e -> e.eventType())
                .contains(AuditEventType.AI_EVAL_FAILED, AuditEventType.AUDIT_FAILED);
        assertThat(conversationRepository.findById(conversationId).orElseThrow().getStatus())
                .isEqualTo(ConversationStatus.FAILED);

        // Now recover AI evaluator and retry -> should reach COMPLETED + SAFE (INV-02, INV-07)
        doReturn(List.of()).when(contextualAiEvaluator).evaluate(any(), anyList(), anyList());

        AuditResponse recoveredAudit = auditService.evaluateConversation(conversationId);

        assertThat(recoveredAudit.id()).isEqualTo(failedAudit.id());
        assertThat(recoveredAudit.status()).isEqualTo(AuditStatus.COMPLETED);
        assertThat(recoveredAudit.verdict()).isEqualTo(AuditVerdict.SAFE);
        assertThat(recoveredAudit.failureReason()).isNull();
        assertThat(recoveredAudit.events())
                .extracting(e -> e.eventType())
                .contains(AuditEventType.AUDIT_RETRIED, AuditEventType.AUDIT_COMPLETED);
        assertThat(conversationRepository.findById(conversationId).orElseThrow().getStatus())
                .isEqualTo(ConversationStatus.COMPLETED);
    }
}
