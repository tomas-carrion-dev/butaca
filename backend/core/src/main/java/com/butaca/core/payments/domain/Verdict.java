package com.butaca.core.payments.domain;

/** What an answer means for an attempt. */
public sealed interface Verdict {

    record Settled(Outcome outcome) implements Verdict {}

    /** The attempt stays unresolved and is checked again later. */
    record Unresolved() implements Verdict {}

    /** The attempt stays unresolved, and a person must look at it. */
    record Alarming(String reason) implements Verdict {}
}
