package com.butaca.messaging;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.modulith.events.IncompleteEventPublications;

/**
 * Delivers, when the service starts, what the process before did not finish. Modulith has an option for it,
 * {@code republish-outstanding-events-on-restart}, but with it one message that cannot be read stops the start.
 * Without this, what was cut halfway would wait for the time of {@code staleness}.
 */
// Modulith recommends the failed ones instead, which leave out what a stopped process was still handling
@SuppressWarnings("removal")
final class UnfinishedMessages implements SmartInitializingSingleton {

    private final IncompleteEventPublications messages;
    private final UnreadableMessages unreadable;

    UnfinishedMessages(IncompleteEventPublications messages, UnreadableMessages unreadable) {
        this.messages = messages;
        this.unreadable = unreadable;
    }

    @Override
    public void afterSingletonsInstantiated() {
        messages.resubmitIncompletePublications(
                message -> unreadable.typeOf(message).isPresent());
    }
}
