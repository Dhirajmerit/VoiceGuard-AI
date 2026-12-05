package com.voiceguard.audit.engine;

import com.voiceguard.conversation.model.ConversationTurn;
import com.voiceguard.policy.model.Policy;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Default deterministic-only contextual evaluator used when external AI evaluation is disabled.
 */
@Component
@ConditionalOnProperty(name = "voiceguard.ai-engine.enabled", havingValue = "false", matchIfMissing = true)
public class NoOpContextualAiEvaluator implements ContextualAiEvaluator {

    @Override
    public List<ViolationCandidate> evaluate(
            UUID conversationId,
            List<ConversationTurn> turns,
            List<Policy> policies
    ) {
        return List.of();
    }
}
