package com.butaca.provider.domain;

import java.util.Optional;
import java.util.Set;

/**
 * A purchase and what already happened with its money.
 *
 * @param movements empty before the authorization, and also if it was declined
 */
public record Payment(Purchase purchase, Set<Movement> movements) {

    public Payment {
        movements = Set.copyOf(movements);
    }

    /** Why the operation is declined. Empty if it is approved. */
    public Optional<DeclineReason> refusalOf(OperationType type) {
        var refusal = switch (type) {
            case AUTHORIZE -> refusalToAuthorize();
            case CAPTURE, VOID -> refusalToEndTheHold();
            case REFUND -> refusalToRefund();
        };
        return refusal.or(() -> refusalOfTheIssuer(type));
    }

    private Optional<DeclineReason> refusalToAuthorize() {
        return purchase.token().isKnown() ? Optional.empty() : Optional.of(DeclineReason.UNKNOWN_TOKEN);
    }

    /** A hold ends once: with a capture or with a void. */
    private Optional<DeclineReason> refusalToEndTheHold() {
        if (!movements.contains(Movement.HOLD)) {
            return Optional.of(DeclineReason.NOT_AUTHORIZED);
        }
        if (movements.contains(Movement.CHARGE)) {
            return Optional.of(DeclineReason.ALREADY_CAPTURED);
        }
        return movements.contains(Movement.RELEASE) ? Optional.of(DeclineReason.ALREADY_VOIDED) : Optional.empty();
    }

    private Optional<DeclineReason> refusalToRefund() {
        if (!movements.contains(Movement.CHARGE)) {
            return Optional.of(DeclineReason.NOT_CAPTURED);
        }
        return movements.contains(Movement.REFUND) ? Optional.of(DeclineReason.ALREADY_REFUNDED) : Optional.empty();
    }

    private Optional<DeclineReason> refusalOfTheIssuer(OperationType type) {
        return purchase.token().behaviourOf(type) == Behaviour.DECLINE
                ? Optional.of(DeclineReason.DECLINED_BY_ISSUER)
                : Optional.empty();
    }
}
