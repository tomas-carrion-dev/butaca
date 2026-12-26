package com.butaca.core.booking.application;

/** Every answer to a request to pay a hold. */
public sealed interface StartOrderResult {

    /** The order exists, now or by an earlier request with the same key. */
    record Started(OrderReading order) implements StartOrderResult {}

    /** The buyer has no such hold. */
    record UnknownHold() implements StartOrderResult {}

    record HoldExpired() implements StartOrderResult {}

    /** The hold was released, is being paid or is already sold. */
    record HoldNotActive() implements StartOrderResult {}

    /** @param places how many attendees the hold needs */
    record WrongNumberOfAttendees(int places) implements StartOrderResult {}

    /** The key belongs to an order with another content. */
    record KeyReused() implements StartOrderResult {}

    record RequestInProgress() implements StartOrderResult {}
}
