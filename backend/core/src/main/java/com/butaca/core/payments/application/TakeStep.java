package com.butaca.core.payments.application;

import com.butaca.core.payments.application.ProviderRequest.FollowUp;
import com.butaca.core.payments.domain.NextStep;
import com.butaca.core.payments.domain.NextStep.Finish;
import com.butaca.core.payments.domain.NextStep.Impossible;
import com.butaca.core.payments.domain.NextStep.Repeated;
import com.butaca.core.payments.domain.NextStep.Request;
import com.butaca.core.payments.domain.NextStep.Wait;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Saves the next step of a locked payment, with its message in the same transaction. */
@Component
class TakeStep {

    private static final Logger LOG = LoggerFactory.getLogger(TakeStep.class);

    private final Payments payments;
    private final PaymentResults results;

    TakeStep(Payments payments, PaymentResults results) {
        this.payments = payments;
        this.results = results;
    }

    /** Returns what must be sent to the provider, if anything. */
    Optional<ProviderRequest> take(Payment payment, NextStep step) {
        return switch (step) {
            case Request(var status, var operation) -> {
                payments.save(payment.withStatus(status));
                var key = payments.startAttempt(payment, operation);
                yield Optional.of(new FollowUp(key, operation, payment.requiredAuthorization()));
            }
            case Finish(var status, var result) -> {
                payments.save(payment.withStatus(status));
                results.publish(result, payment.order(), payment.correlationId());
                yield Optional.empty();
            }
            case Wait(var status) -> {
                payments.save(payment.withStatus(status));
                yield Optional.empty();
            }
            case Repeated() -> Optional.empty();
            case Impossible() -> {
                LOG.error(
                        "Command rejected: payment {} of order {} is {}. Correlation id {}",
                        payment.id(),
                        payment.order().value(),
                        payment.status(),
                        payment.correlationId());
                yield Optional.empty();
            }
        };
    }
}
