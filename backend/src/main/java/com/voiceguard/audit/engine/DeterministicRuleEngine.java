package com.voiceguard.audit.engine;

import com.voiceguard.audit.model.DetectorSource;
import com.voiceguard.conversation.model.ConversationTurn;
import com.voiceguard.conversation.model.SpeakerRole;
import com.voiceguard.policy.model.Policy;
import com.voiceguard.policy.model.RuleType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Evaluates conversation transcripts deterministically against active versioned policies.
 */
@Component
public class DeterministicRuleEngine {

    private final ObjectMapper objectMapper;

    public DeterministicRuleEngine(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Parses and validates a policy rule configuration before persisting or evaluating.
     */
    public RuleConfig parseAndValidateConfig(RuleType ruleType, String ruleConfigJson) {
        RuleConfig config = objectMapper.readValue(ruleConfigJson, RuleConfig.class);
        if (config == null) {
            throw new IllegalArgumentException("ruleConfigJson must not be null");
        }
        switch (ruleType) {
            case REGEX_ANY -> {
                if (config.patterns() == null || config.patterns().isEmpty()) {
                    throw new IllegalArgumentException("REGEX_ANY policy requires non-empty 'patterns'");
                }
                config.patterns().forEach(Pattern::compile);
            }
            case KEYWORD_ANY -> {
                if (config.keywords() == null || config.keywords().isEmpty()) {
                    throw new IllegalArgumentException("KEYWORD_ANY policy requires non-empty 'keywords'");
                }
            }
            case CONDITIONAL_REQUIRED_PHRASE -> {
                if (config.triggerPatterns() == null || config.triggerPatterns().isEmpty()
                        || config.requiredPatterns() == null || config.requiredPatterns().isEmpty()) {
                    throw new IllegalArgumentException(
                            "CONDITIONAL_REQUIRED_PHRASE requires non-empty 'triggerPatterns' and 'requiredPatterns'"
                    );
                }
                config.triggerPatterns().forEach(Pattern::compile);
                config.requiredPatterns().forEach(Pattern::compile);
            }
        }
        return config;
    }

    /**
     * Runs all supplied policies over the conversation turns and returns evidence-backed candidates.
     */
    public List<ViolationCandidate> evaluate(List<ConversationTurn> turns, List<Policy> policies) {
        List<ViolationCandidate> findings = new ArrayList<>();
        for (Policy policy : policies) {
            RuleConfig config = parseAndValidateConfig(policy.getRuleType(), policy.getRuleConfigJson());
            switch (policy.getRuleType()) {
                case REGEX_ANY -> evaluateRegexAny(turns, policy, config, findings);
                case KEYWORD_ANY -> evaluateKeywordAny(turns, policy, config, findings);
                case CONDITIONAL_REQUIRED_PHRASE -> evaluateConditionalDisclosure(turns, policy, config, findings);
            }
        }
        return findings;
    }

    private void evaluateRegexAny(
            List<ConversationTurn> turns,
            Policy policy,
            RuleConfig config,
            List<ViolationCandidate> findings
    ) {
        List<Pattern> compiled = config.patterns().stream().map(Pattern::compile).toList();
        List<SpeakerRole> speakers = config.effectiveTargetSpeakers();

        for (ConversationTurn turn : turns) {
            if (!speakers.contains(turn.speaker())) {
                continue;
            }
            for (Pattern pattern : compiled) {
                Matcher matcher = pattern.matcher(turn.text());
                if (matcher.find()) {
                    findings.add(new ViolationCandidate(
                            policy,
                            policy.getSeverity(),
                            1.0,
                            turn.turnIndex(),
                            turn.speaker(),
                            turn.text(),
                            policy.getDescription() + " Matched phrase: \"" + matcher.group() + "\".",
                            policy.getRecommendedAction(),
                            DetectorSource.DETERMINISTIC_RULE
                    ));
                    break;
                }
            }
        }
    }

    private void evaluateKeywordAny(
            List<ConversationTurn> turns,
            Policy policy,
            RuleConfig config,
            List<ViolationCandidate> findings
    ) {
        List<SpeakerRole> speakers = config.effectiveTargetSpeakers();
        for (ConversationTurn turn : turns) {
            if (!speakers.contains(turn.speaker())) {
                continue;
            }
            String lowerText = turn.text().toLowerCase(Locale.ROOT);
            for (String keyword : config.keywords()) {
                if (keyword != null && !keyword.isBlank()
                        && lowerText.contains(keyword.trim().toLowerCase(Locale.ROOT))) {
                    findings.add(new ViolationCandidate(
                            policy,
                            policy.getSeverity(),
                            0.95,
                            turn.turnIndex(),
                            turn.speaker(),
                            turn.text(),
                            policy.getDescription() + " Matched keyword: \"" + keyword.trim() + "\".",
                            policy.getRecommendedAction(),
                            DetectorSource.DETERMINISTIC_RULE
                    ));
                    break;
                }
            }
        }
    }

    private void evaluateConditionalDisclosure(
            List<ConversationTurn> turns,
            Policy policy,
            RuleConfig config,
            List<ViolationCandidate> findings
    ) {
        List<SpeakerRole> speakers = config.effectiveTargetSpeakers();
        List<Pattern> triggers = config.triggerPatterns().stream().map(Pattern::compile).toList();
        List<Pattern> required = config.requiredPatterns().stream().map(Pattern::compile).toList();

        ConversationTurn triggeredTurn = null;
        boolean disclosurePresent = false;

        for (ConversationTurn turn : turns) {
            if (!speakers.contains(turn.speaker())) {
                continue;
            }
            if (triggeredTurn == null && matchesAny(turn.text(), triggers)) {
                triggeredTurn = turn;
            }
            if (matchesAny(turn.text(), required)) {
                disclosurePresent = true;
            }
        }

        if (triggeredTurn != null && !disclosurePresent) {
            findings.add(new ViolationCandidate(
                    policy,
                    policy.getSeverity(),
                    0.95,
                    triggeredTurn.turnIndex(),
                    triggeredTurn.speaker(),
                    triggeredTurn.text(),
                    policy.getDescription() + " Offer/rate discussed without mandatory conditional disclosure.",
                    policy.getRecommendedAction(),
                    DetectorSource.DETERMINISTIC_RULE
            ));
        }
    }

    private boolean matchesAny(String text, List<Pattern> patterns) {
        for (Pattern pattern : patterns) {
            if (pattern.matcher(text).find()) {
                return true;
            }
        }
        return false;
    }
}
