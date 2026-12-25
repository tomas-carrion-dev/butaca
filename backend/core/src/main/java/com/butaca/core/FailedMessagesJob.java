package com.butaca.core;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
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

    /**
     * Modulith takes the oldest messages up to this number, and only then looks at the filter. With a
     * small batch, a few messages that always fail would fill it and hide the rest for ever.
     */
    private static final int BATCH_SIZE = 1_000;

    private final FailedEventPublications failedMessages;
    private final EventsProperties properties;
    private final AtomicBoolean running = new AtomicBoolean();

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
            failedMessages.resubmit(ResubmissionOptions.defaults()
                    .withBatchSize(BATCH_SIZE)
                    .withFilter(message -> takeIfDue(message, now)));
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
        if (failures >= properties.attemptsBeforeAlert()) {
            // Never the message itself: it can have names and the payment token
            LOG.error(
                    "Message {} of type {} has failed {} times. It will be delivered again",
                    message.getIdentifier(),
                    typeOf(message),
                    failures);
        }
        return true;
    }

    /** Modulith reads the message here. An error would end the run, and no other message would be delivered. */
    private static String typeOf(EventPublication message) {
        try {
            return message.getEvent().getClass().getName();
        } catch (RuntimeException e) {
            return "unreadable (" + e.getClass().getSimpleName() + ")";
        }
    }
}
