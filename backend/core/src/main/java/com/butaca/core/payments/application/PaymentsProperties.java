package com.butaca.core.payments.application;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param readTimeout how long a call waits for the answer
 * @param maxConcurrentCalls calls to the provider at once, in each instance
 * @param dispatchMargin a request that has not left this long after it was saved is never sent
 * @param maxProcessingTime the provider processes a request within this time or never
 * @param reconciliationInterval how often the unresolved attempts are looked for
 * @param longestCheckDelay limit of the growing pause between two checks of an attempt
 * @param alertAfter an attempt without a result for this long needs a person
 */
@Validated
@ConfigurationProperties("butaca.payments")
public record PaymentsProperties(
        @NotNull URI providerUrl,
        @NotNull @DurationMin(millis = 1) Duration connectTimeout,
        @NotNull @DurationMin(millis = 1) Duration readTimeout,
        @Positive int maxConcurrentCalls,
        @NotNull @DurationMin(millis = 1) Duration dispatchMargin,
        @NotNull @DurationMin(millis = 1) Duration maxProcessingTime,
        @NotNull @DurationMin(millis = 1) Duration reconciliationInterval,
        @NotNull @DurationMin(millis = 1) Duration longestCheckDelay,
        @NotNull @DurationMin(millis = 1) Duration alertAfter) {

    /** Without a host or a scheme, such as "localhost:8092", every call would fail. */
    @AssertTrue(message = "the address of the provider must be complete, such as http://localhost:8092") boolean isProviderUrlComplete() {
        if (providerUrl == null) {
            return true;
        }
        var scheme = providerUrl.getScheme();
        return providerUrl.getHost() != null && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
    }

    /** Since an attempt is saved, the time after which its call has ended or never started. */
    public Duration longestCall() {
        return dispatchMargin.plus(connectTimeout).plus(readTimeout);
    }

    /** Since an attempt is saved, the time after which "not found" is definite. */
    public Duration longestUncertainty() {
        return longestCall().plus(maxProcessingTime);
    }
}
