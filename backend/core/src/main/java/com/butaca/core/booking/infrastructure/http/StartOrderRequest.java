package com.butaca.core.booking.infrastructure.http;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Pays a hold.
 *
 * @param attendees one per ticket, in the order of the seats of the hold
 * @param paymentToken the provider's reference to a payment method. Never a card number
 */
record StartOrderRequest(
        @NotNull UUID holdId,
        @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid AttendeeRequest> attendees,
        @NotBlank @Size(max = 200) String paymentToken) {

    List<String> names() {
        return attendees.stream().map(AttendeeRequest::name).toList();
    }

    /** Leaves out the names and the token, because they are never logged. */
    @Override
    public String toString() {
        return "StartOrderRequest[holdId=%s]".formatted(holdId);
    }

    /** @param name personal data */
    record AttendeeRequest(
            @NotBlank @StorableText @Size(max = 200) String name) {

        /** Leaves the name out, because personal data is never logged. */
        @Override
        public String toString() {
            return "AttendeeRequest[]";
        }
    }
}
