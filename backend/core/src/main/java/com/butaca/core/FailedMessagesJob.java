package com.butaca.core;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Delivers again the messages whose listener failed. By itself, Modulith only does it when the
 * application starts. It is here because it serves every module.
 *
 * <p>At a fixed rate, because Spring runs every fixed-delay job in one thread. Then Spring does not
 * wait for the run before, so this class does. Several instances can run at once: a message may be
 * delivered twice, which every listener accepts.
 */
@Component
@EnableScheduling
@EnableConfigurationProperties(EventsProperties.class)
class FailedMessagesJob {

    private static final Logger LOG = LoggerFactory.getLogger(FailedMessagesJob.class);

    private final FailedEventPublications failedMessages;
    private final EventsProperties properties;
    private final AtomicBoolean running = new AtomicBoolean();

    /** The ones already reported by this process. Never more than a batch, which is all that a run can find. */
    private final Set<UUID> unreadable = ConcurrentHashMap.newKeySet();

    FailedMessagesJob(FailedEventPublications failedMessages, EventsProperties properties) {
        this.failedMessages = failedMessages;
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
        var type = typeOf(message);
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

    /**
     * Empty if the message cannot be read, such as one that an older version saved in another format.
     * Modulith would fail in the middle of the run, and the messages after it would not be delivered.
     */
    private Optional<String> typeOf(EventPublication message) {
        try {
            return Optional.of(message.getEvent().getClass().getName());
        } catch (RuntimeException e) {
            if (!unreadable.contains(message.getIdentifier())) {
                if (unreadable.size() >= properties.batchSize()) {
                    // Some of them are no longer in the database. The others are reported again
                    unreadable.clear();
                }
                unreadable.add(message.getIdentifier());
                // Without the exception, whose text can have a part of the message
                LOG.error(
                        "Message {} cannot be read ({}). It will not be delivered",
                        message.getIdentifier(),
                        e.getClass().getSimpleName());
            }
            return Optional.empty();
        }
    }
}
