package com.voiceguard.audit.engine;

import com.voiceguard.conversation.model.ConversationTurn;
import com.voiceguard.policy.model.Policy;
import java.util.List;
import java.util.UUID;

/**
 * Extension point for AI-assisted contextual evaluation (integrated with Python engine in later milestone).
 */
public interface ContextualAiEvaluator {

    List<ViolationCandidate> evaluate(UUID conversationId, List<ConversationTurn> turns, List<Policy> policies);
}
