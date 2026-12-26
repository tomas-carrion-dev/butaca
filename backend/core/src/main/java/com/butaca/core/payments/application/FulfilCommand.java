package com.butaca.core.payments.application;

import com.butaca.core.payments.application.ProviderRequest.Authorize;
import com.butaca.core.payments.domain.NextStep;
import com.butaca.core.payments.domain.NextStep.Finish;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.core.payments.domain.PaymentStatus;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Does what Booking asks for. A repeated command calls nobody: if its attempt is still unresolved,
 * {@link ReconcileAttempts} ends it.
 */
@Service
public class FulfilCommand {

    private static final Logger LOG = LoggerFactory.getLogger(FulfilCommand.class);

    private final Payments payments;
    private final TakeStep takeStep;
    private final AskProvider askProvider;
    private final ProviderTurns turns;

    FulfilCommand(Payments payments, TakeStep takeStep, AskProvider askProvider, ProviderTurns turns) {
        this.payments = payments;
        this.takeStep = takeStep;
        this.askProvider = askProvider;
        this.turns = turns;
    }

    public void authorize(PaymentOrder order, Purchase purchase) {
        inTurn(() -> payments.createToAuthorize(order, purchase.amount())
                .map(payment -> new Authorize(payments.startAttempt(payment, Operation.AUTHORIZE), purchase)));
    }

    public void capture(PaymentOrder order) {
        inTurn(() -> follow(order, Operation.CAPTURE, PaymentStatus::capture));
    }

    public void refund(PaymentOrder order) {
        inTurn(() -> follow(order, Operation.REFUND, PaymentStatus::refund));
    }

    /** It can arrive before the authorization, which then finds the payment voided and does nothing. */
    public void voidPayment(PaymentOrder order) {
        inTurn(() -> {
            var created = payments.createVoided(order);
            return created.isPresent()
                    ? takeStep.take(created.get(), new Finish(PaymentStatus.VOIDED, PaymentResult.VOIDED))
                    : follow(order, Operation.VOID, PaymentStatus::voidPayment);
        });
    }

    private Optional<ProviderRequest> follow(
            PaymentOrder order, Operation operation, Function<PaymentStatus, NextStep> command) {
        var found = payments.lock(order.id());
        if (found.isEmpty()) {
            LOG.error(
                    "Command rejected: order {} has no payment for {}. Correlation id {}",
                    order.id().value(),
                    operation,
                    order.correlationId());
            return Optional.empty();
        }
        var payment = found.get();
        return payments.hasAttempt(payment, operation)
                ? Optional.empty()
                : takeStep.take(payment, command.apply(payment.status()));
    }

    private void inTurn(Supplier<Optional<ProviderRequest>> decision) {
        turns.take();
        try {
            askProvider.ask(decision);
        } finally {
            turns.giveBack();
        }
    }
}
