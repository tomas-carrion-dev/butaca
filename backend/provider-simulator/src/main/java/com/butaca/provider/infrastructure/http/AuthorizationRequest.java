package com.butaca.provider.infrastructure.http;

import com.butaca.provider.domain.PaymentToken;
import com.butaca.provider.domain.Purchase;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/** @param reference how the merchant calls this purchase */
record AuthorizationRequest(
        @NotNull @Pattern(regexp = PRINTABLE) String reference,
        @NotNull @Positive Long amountMinorUnits,
        @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotNull String paymentToken) {

    private static final String PRINTABLE = "[!-~]{1,100}";

    /** A rule of its own, because an error of the field would carry the token to the log. */
    @AssertTrue boolean isPaymentTokenReadable() {
        return paymentToken == null || paymentToken.matches(PRINTABLE);
    }

    /** Only for a valid request. */
    Purchase purchase() {
        return new Purchase(reference, amountMinorUnits, currency, new PaymentToken(paymentToken));
    }

    /** Leaves the token out, because Spring logs the requests at DEBUG. */
    @Override
    public String toString() {
        return "AuthorizationRequest[reference=%s, amountMinorUnits=%s, currency=%s]"
                .formatted(reference, amountMinorUnits, currency);
    }
}
