package com.butaca.core.booking.application;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param holdDuration how long a buyer has to pay
 * @param sweepInterval pause between two runs of the expiry job
 * @param sweepBatchSize holds that the expiry job returns in one transaction
 * @param orderDeadline how long an order waits for the authorization of its payment. It must be longer
 *     than what Payments needs to say that nobody processed it
 * @param deadlineInterval how often the orders without an authorization in time are looked for
 * @param stuckAfter an order that waits this long in any later status needs a person
 * @param stuckInterval how often those orders are looked for
 * @param orderBatchSize orders that each of the two searches reads at once
 */
@Validated
@ConfigurationProperties("butaca.booking")
public record BookingProperties(
        @NotNull @DurationMin(seconds = 1) Duration holdDuration,
        @NotNull @DurationMin(millis = 1) Duration sweepInterval,
        @Positive int sweepBatchSize,
        @NotNull @DurationMin(seconds = 1) Duration orderDeadline,
        @NotNull @DurationMin(millis = 1) Duration deadlineInterval,
        @NotNull @DurationMin(millis = 1) Duration stuckAfter,
        @NotNull @DurationMin(millis = 1) Duration stuckInterval,
        @Positive int orderBatchSize) {}
