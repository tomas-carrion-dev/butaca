package com.butaca.core.payments.application;

import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.Outcome;
import com.butaca.core.payments.domain.ProviderAnswer;
import com.butaca.core.payments.domain.ProviderAnswer.Approved;
import com.butaca.core.payments.domain.Verdict.Alarming;
import com.butaca.core.payments.domain.Verdict.Settled;
import com.butaca.core.payments.domain.Verdict.Unresolved;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Saves what the provider answered to an attempt. Runs inside a transaction. */
@Component
class RecordAnswer {

    private static final Logger LOG = LoggerFactory.getLogger(RecordAnswer.class);

    private final Payments payments;
    private final TakeStep takeStep;
    private final PaymentsProperties properties;

    RecordAnswer(Payments payments, TakeStep takeStep, PaymentsProperties properties) {
        this.payments = payments;
        this.takeStep = takeStep;
        this.properties = properties;
    }

    /** Returns what must be sent next: the void that Booking asked for during the authorization. */
    Optional<ProviderRequest> record(UUID key, Operation operation, ProviderAnswer answer) {
        var payment = payments.lockByAttempt(key);
        return switch (operation.verdictOn(answer)) {
            case Settled(var outcome) -> settle(key, outcome, withAuthorizationOf(answer, payment));
            case Unresolved() -> {
                payments.markUnknown(key);
                alertOnce(key, properties.alertAfter(), payment, "it has no result for too long");
                yield Optional.empty();
            }
            case Alarming(var reason) -> {
                payments.markUnknown(key);
                alertOnce(key, Duration.ZERO, payment, reason);
                yield Optional.empty();
            }
        };
    }

    private static Payment withAuthorizationOf(ProviderAnswer answer, Payment payment) {
        return payment.authorizationId() == null && answer instanceof Approved(var authorization)
                ? payment.withAuthorization(authorization)
                : payment;
    }

    private Optional<ProviderRequest> settle(UUID key, Outcome outcome, Payment payment) {
        if (payments.resolve(key, outcome)) {
            return takeStep.take(payment, payment.status().after(outcome));
        }
        if (outcome == Outcome.APPROVED && payments.endedAs(key, Outcome.NOT_PROCESSED)) {
            // The provider broke its maximum time, or this process stopped just before sending
            LOG.error(
                    "Funds reserved after the attempt {} ended as not processed: payment {} of order {}. Correlation id {}",
                    key,
                    payment.id(),
                    payment.order().value(),
                    payment.correlationId());
        }
        return Optional.empty();
    }

    private void alertOnce(UUID key, Duration age, Payment payment, String reason) {
        if (payments.raiseAlert(key, age)) {
            LOG.error(
                    "Unresolved attempt {} of payment {} of order {}: {}. Correlation id {}",
                    key,
                    payment.id(),
                    payment.order().value(),
                    reason,
                    payment.correlationId());
        }
    }
}
