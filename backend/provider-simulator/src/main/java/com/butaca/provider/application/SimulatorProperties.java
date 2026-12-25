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
        @NotNull @DurationMin(millis = 1) @DurationMax(seconds = MAXIMUM_PROCESSING_SECONDS)
        Duration slowAnswer,

        @NotNull @DurationMin(millis = 1) @DurationMax(seconds = MAXIMUM_PROCESSING_SECONDS)
        Duration lateProcessing) {

    /** Promised in the README: after this time, a key that is not found was never processed. */
    static final long MAXIMUM_PROCESSING_SECONDS = 10;
}
