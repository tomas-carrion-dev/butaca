package com.butaca.messaging;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Delivers again the messages whose listener failed, which Modulith does not do by itself. It also sends
 * again what Kafka did not confirm.
 *
 * <p>At a fixed rate, because Spring runs every fixed-delay job in one thread. Then Spring does not
 * wait for the run before, so this class does. Several instances can run at once: a message may be
 * delivered twice, which every listener accepts.
 */
@EnableScheduling
class FailedMessagesJob {

    private static final Logger LOG = LoggerFactory.getLogger(FailedMessagesJob.class);

    private final FailedEventPublications failedMessages;
    private final UnreadableMessages unreadable;
    private final EventsProperties properties;
    private final AtomicBoolean running = new AtomicBoolean();

    FailedMessagesJob(
            FailedEventPublications failedMessages, UnreadableMessages unreadable, EventsProperties properties) {
        this.failedMessages = failedMessages;
        this.unreadable = unreadable;
        this.properties = properties;
    }

    @Scheduled(
            initialDelayString = "${butaca.events.resubmission-interval}",
            fixedRateString = "${butaca.events.resubmission-interval}")
    void run() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            var now = Instant.now();
            var taken = new AtomicInteger();
            // Modulith reads the oldest messages up to the size of the batch, and only then looks at the
            // filter. That is why the limit of deliveries is in the filter: with a small batch, a few
            // messages that always fail would fill it and hide the rest for ever
            failedMessages.resubmit(ResubmissionOptions.defaults()
                    .withBatchSize(properties.batchSize())
                    .withFilter(message -> {
                        if (taken.get() == properties.deliveriesPerRun() || !takeIfDue(message, now)) {
                            return false;
                        }
                        taken.incrementAndGet();
                        return true;
                    }));
        } finally {
            running.set(false);
        }
    }

    private boolean takeIfDue(EventPublication message, Instant now) {
        int failures = message.getCompletionAttempts();
        if (message.getLastPublicationDate()
                .plus(properties.waitAfter(failures))
                .isAfter(now)) {
            return false;
        }
        var type = unreadable.typeOf(message);
        if (type.isEmpty()) {
            return false;
        }
        if (failures >= properties.attemptsBeforeAlert()) {
            // Never the message itself: it can have names and the payment token
            LOG.error(
                    "Message {} of type {} has failed {} times. It will be delivered again",
                    message.getIdentifier(),
                    type.get(),
                    failures);
        }
        return true;
    }
}
