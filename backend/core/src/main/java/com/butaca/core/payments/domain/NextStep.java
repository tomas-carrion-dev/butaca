package com.butaca.core.payments.domain;

/** What a payment does after a command or an answer. */
public sealed interface NextStep {

    /** Changes the state and asks the provider for an operation. */
    record Request(PaymentStatus status, Operation operation) implements NextStep {}

    /** Changes the state and tells Booking. */
    record Finish(PaymentStatus status, PaymentResult result) implements NextStep {}

    /** Changes the state and waits for the answer that is still missing. */
    record Wait(PaymentStatus status) implements NextStep {}

    /** The command was already handled. */
    record Repeated() implements NextStep {}

    /** Booking never asks for this in this state, so nothing is done and a person must look at it. */
    record Impossible() implements NextStep {}
}
