package com.butaca.provider.domain;

import java.util.Arrays;
import java.util.Locale;

/** Stands for a test card. It says which operation behaves in a special way: the others go well. */
public record PaymentToken(String value) {

    private static final String ALWAYS_APPROVED = "tok_ok";

    public boolean isKnown() {
        return value.equals(ALWAYS_APPROVED)
                || Arrays.stream(OperationType.values()).anyMatch(type -> behaviourOf(type) != Behaviour.APPROVE);
    }

    public Behaviour behaviourOf(OperationType type) {
        return Arrays.stream(Behaviour.values())
                .filter(behaviour -> value.equals(name(type, behaviour)))
                .findFirst()
                .orElse(Behaviour.APPROVE);
    }

    private static String name(OperationType type, Behaviour behaviour) {
        return "tok_%s_%s".formatted(type, behaviour).toLowerCase(Locale.ROOT);
    }

    /** Leaves the token out, because it is never logged. */
    @Override
    public String toString() {
        return "PaymentToken[]";
    }
}
