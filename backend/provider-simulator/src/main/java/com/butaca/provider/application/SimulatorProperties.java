package com.butaca.provider.application;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param slowAnswer how long a slow operation takes to answer, once processed
 * @param lateProcessing how long a late operation waits before it is processed
 */
@Validated
@ConfigurationProperties("provider-simulator")
public record SimulatorProperties(
        @NotNull @DurationMin(millis = 1) @DurationMax(seconds = 10)
        Duration slowAnswer,

        @NotNull @DurationMin(millis = 1) @DurationMax(seconds = LONGEST_WAIT_SECONDS)
        Duration lateProcessing) {

    /**
     * The README promises that everything is processed within 10 seconds. The other 5 are for the
     * database: 2 to get a connection and 3 for the transaction.
     */
    static final long LONGEST_WAIT_SECONDS = 5;
}
