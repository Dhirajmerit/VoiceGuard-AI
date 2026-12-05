package com.voiceguard.audit.engine;

/**
 * Thrown when the external AI evaluation service fails, times out, or returns an invalid payload (INV-05).
 */
public class AiEvaluationException extends RuntimeException {

    public AiEvaluationException(String message) {
        super(message);
    }

    public AiEvaluationException(String message, Throwable cause) {
        super(message, cause);
    }
}
