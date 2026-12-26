package com.butaca.provider.application;

import com.butaca.provider.domain.Operation;

/** What the merchant sees. */
public sealed interface Reply {

    /** The result of the operation, now or from the first time that this key was used. */
    record Answered(Operation operation) implements Reply {}

    /** The operation is processed, but its answer takes a while. */
    record AnsweredSlowly(Operation operation) implements Reply {}

    record NeverAnswered() implements Reply {}

    /** The key already belongs to a request with another content. */
    record KeyReused() implements Reply {}

    record UnknownAuthorization() implements Reply {}
}
