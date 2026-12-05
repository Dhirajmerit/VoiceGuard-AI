package com.voiceguard.messaging.service;

import com.voiceguard.messaging.dto.AuditJobMessage;

/**
 * Dispatches audit job messages to the configured asynchronous transport (RabbitMQ or local executor).
 */
public interface AuditJobDispatcher {

    void dispatch(AuditJobMessage message);
}
