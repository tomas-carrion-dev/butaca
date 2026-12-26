package com.butaca.core.payments.application;

import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.Outcome;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Port: the saved payments and their attempts. Whoever changes a payment locks it first, so a command
 * and an answer never change it at once.
 */
public interface Payments {

    /** Empty if the order already has a payment. */
    Optional<Payment> createToAuthorize(PaymentOrder order, Money amount);

    /** For an order without anything to void. Empty if it already has a payment. */
    Optional<Payment> createVoided(PaymentOrder order);

    Optional<Payment> lock(OrderId order);

    Payment lockByAttempt(UUID key);

    void save(Payment payment);

    boolean hasAttempt(Payment payment, Operation operation);

    /** Saves the attempt as requested. Returns its key. */
    UUID startAttempt(Payment payment, Operation operation);

    /** False if the attempt was already resolved. */
    boolean resolve(UUID key, Outcome outcome);

    void markUnknown(UUID key);

    boolean endedAs(UUID key, Outcome outcome);

    /** True only once for each attempt, when it is at least this old. */
    boolean raiseAlert(UUID key, Duration age);

    /** Moves the next check of the attempt forward, so nobody else takes it in the meantime. */
    Optional<DueAttempt> takeDueAttempt();
}
