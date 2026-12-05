package com.voiceguard.audit.engine;

import com.voiceguard.conversation.model.SpeakerRole;
import java.util.List;

/**
 * Deserialized JSON configuration for a deterministic {@link com.voiceguard.policy.model.Policy}.
 */
public record RuleConfig(
        List<SpeakerRole> targetSpeakers,
        List<String> patterns,
        List<String> keywords,
        List<String> triggerPatterns,
        List<String> requiredPatterns
) {
    public List<SpeakerRole> effectiveTargetSpeakers() {
        return (targetSpeakers == null || targetSpeakers.isEmpty())
                ? List.of(SpeakerRole.AGENT)
                : targetSpeakers;
    }
}
