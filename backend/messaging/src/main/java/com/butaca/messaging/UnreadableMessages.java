package com.butaca.messaging;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.EventPublication;

/**
 * Finds the messages of the registry that cannot be read, such as one that an older version saved in another
 * format, and reports each one once. Modulith would fail in the middle, and the messages after it would not be
 * delivered.
 */
final class UnreadableMessages {

    private static final Logger LOG = LoggerFactory.getLogger(UnreadableMessages.class);

    private final int limit;

    /** The ones already reported by this process. Never more than the limit. */
    private final Set<UUID> reported = ConcurrentHashMap.newKeySet();

    /** @param limit of the ones that it remembers */
    UnreadableMessages(int limit) {
        this.limit = limit;
    }

    /** Empty if the message cannot be read. */
    Optional<String> typeOf(EventPublication message) {
        try {
            return Optional.of(message.getEvent().getClass().getName());
        } catch (RuntimeException e) {
            report(message.getIdentifier(), e);
            return Optional.empty();
        }
    }

    private void report(UUID message, RuntimeException error) {
        if (reported.contains(message)) {
            return;
        }
        if (reported.size() >= limit) {
            // Some of them are no longer in the database. The others are reported again
            reported.clear();
        }
        reported.add(message);
        LOG.error("Message {} cannot be read ({}). It will not be delivered", message, Failure.describe(error));
    }
}
