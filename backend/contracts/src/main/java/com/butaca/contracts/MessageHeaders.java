package com.butaca.contracts;

import java.time.Instant;
import java.util.UUID;

/**
 * What every message carries besides its content.
 *
 * @param messageId identifies the message. It is the same when the message is delivered again
 * @param correlationId shared by every message that comes from the same request
 */
public record MessageHeaders(UUID messageId, Instant occurredAt, UUID correlationId) {}
