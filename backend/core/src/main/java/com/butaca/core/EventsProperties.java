package com.butaca.core;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param resubmissionInterval how often the failed messages are looked for
 * @param batchSize failed messages that each run reads, the oldest first. It must be large, so that the
 *     ones that always fail do not hide the rest
 * @param deliveriesPerRun limit of the messages that each run delivers, so that they do not take all the
 *     connections to the database at once
 * @param shortestWait after the first failure of a message. It doubles with each one
 * @param longestWait limit of the growing wait
 * @param attemptsBeforeAlert from this attempt, each failure is logged as an error
 */
@Validated
@ConfigurationProperties("butaca.events")
record EventsProperties(
        @NotNull @DurationMin(millis = 1) Duration resubmissionInterval,
        @Positive int batchSize,
        @Positive int deliveriesPerRun,
        @NotNull @DurationMin(millis = 1) Duration shortestWait,
        @NotNull @DurationMin(millis = 1) Duration longestWait,
        @Positive int attemptsBeforeAlert) {

    /** Otherwise the shortest wait would never be used. */
    @AssertTrue(message = "the shortest wait must not be longer than the longest one") boolean isShortestWaitWithinLongest() {
        return shortestWait == null || longestWait == null || shortestWait.compareTo(longestWait) <= 0;
    }

    /** @param failures of the message, at least one */
    Duration waitAfter(int failures) {
        var wait = shortestWait;
        for (int failure = 1; failure < failures && wait.compareTo(longestWait) < 0; failure++) {
            wait = wait.multipliedBy(2);
        }
        return wait.compareTo(longestWait) < 0 ? wait : longestWait;
    }
}
