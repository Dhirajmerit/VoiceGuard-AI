package com.voiceguard.audit.engine;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for the external Python AI contextual evaluation service.
 */
@ConfigurationProperties(prefix = "voiceguard.ai-engine")
public record AiEngineProperties(
        boolean enabled,
        String baseUrl,
        int connectTimeoutMs,
        int readTimeoutMs
) {
    public int effectiveConnectTimeoutMs() {
        return connectTimeoutMs > 0 ? connectTimeoutMs : 2000;
    }

    public int effectiveReadTimeoutMs() {
        return readTimeoutMs > 0 ? readTimeoutMs : 5000;
    }
}
