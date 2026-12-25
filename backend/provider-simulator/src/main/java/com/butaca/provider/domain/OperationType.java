package com.butaca.provider.domain;

public enum OperationType {
    AUTHORIZE(Movement.HOLD),
    CAPTURE(Movement.CHARGE),
    VOID(Movement.RELEASE),
    REFUND(Movement.REFUND);

    private final Movement movement;

    OperationType(Movement movement) {
        this.movement = movement;
    }

    /** What an approved operation writes in the ledger. */
    public Movement movement() {
        return movement;
    }
}
