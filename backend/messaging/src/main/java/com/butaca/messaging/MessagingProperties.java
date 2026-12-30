package com.butaca.messaging;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param connectionTimeout how long a send waits until Kafka answers for the first time
 * @param confirmationTimeout how long it then waits for the confirmation, with the attempts of the client
 * @param shortestWait after the first failure of a received message. It doubles with each one
 * @param longestWait limit of the growing wait
 * @param attemptsPerMessage deliveries of a message whose handler fails, before the dead-letter topic
 * @param attemptsBeforeAlert from this attempt, each transient failure is logged as an error
 */
@Validated
@ConfigurationProperties("butaca.messaging")
record MessagingProperties(
        @DefaultValue("10s") @NotNull @DurationMin(millis = 1)
        Duration connectionTimeout,

        @DefaultValue("30s") @NotNull @DurationMin(seconds = 1)
        Duration confirmationTimeout,

        @DefaultValue("1s") @NotNull @DurationMin(millis = 1)
        Duration shortestWait,

        @DefaultValue("1m") @NotNull @DurationMin(millis = 1)
        Duration longestWait,

        @DefaultValue("4") @Positive int attemptsPerMessage,
        @DefaultValue("10") @Positive int attemptsBeforeAlert) {

    /** Without asking for messages for this long, Kafka gives the partitions to another consumer. */
    static final Duration MAX_POLL_INTERVAL = Duration.ofMinutes(5);

    @AssertTrue(message = "the shortest wait must not be longer than the longest one") boolean isShortestWaitWithinLongest() {
        return shortestWait == null || longestWait == null || shortestWait.compareTo(longestWait) <= 0;
    }

    @AssertTrue(message = "the longest wait must be shorter than the time that Kafka allows between polls") boolean isLongestWaitWithinPollInterval() {
        return longestWait == null || longestWait.compareTo(MAX_POLL_INTERVAL) < 0;
    }

    Duration longestSend() {
        return connectionTimeout.plus(confirmationTimeout);
    }

    GrowingWait growingWait() {
        return new GrowingWait(shortestWait, longestWait);
    }
}
