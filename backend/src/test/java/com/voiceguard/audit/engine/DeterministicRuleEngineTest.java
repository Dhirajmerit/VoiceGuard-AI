package com.voiceguard.audit.engine;

import static org.assertj.core.api.Assertions.assertThat;

import com.voiceguard.conversation.model.ConversationTurn;
import com.voiceguard.conversation.model.SpeakerRole;
import com.voiceguard.policy.model.Policy;
import com.voiceguard.policy.model.RuleType;
import com.voiceguard.policy.model.Severity;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class DeterministicRuleEngineTest {

    private final DeterministicRuleEngine ruleEngine = new DeterministicRuleEngine(new ObjectMapper());

    @Test
    void shouldDetectLoanGuaranteeAndExtractEvidence() {
        Policy guaranteePolicy = new Policy(
                UUID.randomUUID(),
                "POL-LOAN-GUARANTEE",
                1,
                "Prohibit Unauthorized Loan Approval Guarantees",
                "Agents cannot guarantee loan approval.",
                Severity.HIGH,
                RuleType.REGEX_ANY,
                "{\"targetSpeakers\":[\"AGENT\"],\"patterns\":[\"(?i)\\\\bloan\\\\s+approval\\\\s+is\\\\s+guaranteed\\\\b\"]}",
                "Escalate for human review.",
                true
        );

        List<ConversationTurn> turns = List.of(
                new ConversationTurn(0, SpeakerRole.CUSTOMER, "Can you assure my loan approval is guaranteed?", 1000L),
                new ConversationTurn(1, SpeakerRole.AGENT, "Yes, your loan approval is guaranteed.", 2500L)
        );

        List<ViolationCandidate> findings = ruleEngine.evaluate(turns, List.of(guaranteePolicy));

        assertThat(findings).hasSize(1);
        ViolationCandidate finding = findings.get(0);
        assertThat(finding.turnIndex()).isEqualTo(1);
        assertThat(finding.speaker()).isEqualTo(SpeakerRole.AGENT);
        assertThat(finding.evidenceQuote()).isEqualTo("Yes, your loan approval is guaranteed.");
        assertThat(finding.severity()).isEqualTo(Severity.HIGH);
    }

    @Test
    void shouldEnforceConditionalDisclosureOnlyWhenMissing() {
        Policy disclosurePolicy = new Policy(
                UUID.randomUUID(),
                "POL-MANDATORY-DISCLOSURE",
                1,
                "Mandatory Loan Terms Disclosure",
                "Loan offers require conditional disclosure.",
                Severity.MEDIUM,
                RuleType.CONDITIONAL_REQUIRED_PHRASE,
                "{\"targetSpeakers\":[\"AGENT\"],\"triggerPatterns\":[\"(?i)\\\\bpersonal\\\\s+loan\\\\b\"],"
                        + "\"requiredPatterns\":[\"(?i)\\\\bsubject\\\\s+to\\\\s+credit\\\\s+approval\\\\b\"]}",
                "Coach agent on disclosure script.",
                true
        );

        List<ConversationTurn> missingDisclosure = List.of(
                new ConversationTurn(0, SpeakerRole.AGENT, "You qualify for a personal loan of 5 lakhs today.", 1000L)
        );
        assertThat(ruleEngine.evaluate(missingDisclosure, List.of(disclosurePolicy))).hasSize(1);

        List<ConversationTurn> compliantTurns = List.of(
                new ConversationTurn(0, SpeakerRole.AGENT, "You qualify for a personal loan of 5 lakhs.", 1000L),
                new ConversationTurn(1, SpeakerRole.AGENT, "Final sanction is subject to credit approval.", 2000L)
        );
        assertThat(ruleEngine.evaluate(compliantTurns, List.of(disclosurePolicy))).isEmpty();
    }

    @Test
    void shouldDetectKeywordAnyViolation() {
        Policy keywordPolicy = new Policy(
                UUID.randomUUID(),
                "POL-CUSTOM-KEYWORD",
                1,
                "Prohibit Unverified Cashback Promise",
                "Agents must not promise instant cashback.",
                Severity.LOW,
                RuleType.KEYWORD_ANY,
                "{\"targetSpeakers\":[\"AGENT\"],\"keywords\":[\"instant cashback\"]}",
                "Review marketing script.",
                true
        );

        List<ConversationTurn> turns = List.of(
                new ConversationTurn(0, SpeakerRole.AGENT, "Sign up now for instant cashback on EMI.", 1500L)
        );

        List<ViolationCandidate> findings = ruleEngine.evaluate(turns, List.of(keywordPolicy));
        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).evidenceQuote()).contains("instant cashback");
    }
}
