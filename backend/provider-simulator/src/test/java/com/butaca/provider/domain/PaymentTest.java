package com.butaca.provider.domain;

import static com.butaca.provider.domain.DeclineReason.ALREADY_CAPTURED;
import static com.butaca.provider.domain.DeclineReason.ALREADY_REFUNDED;
import static com.butaca.provider.domain.DeclineReason.ALREADY_VOIDED;
import static com.butaca.provider.domain.DeclineReason.DECLINED_BY_ISSUER;
import static com.butaca.provider.domain.DeclineReason.NOT_AUTHORIZED;
import static com.butaca.provider.domain.DeclineReason.NOT_CAPTURED;
import static com.butaca.provider.domain.DeclineReason.UNKNOWN_TOKEN;
import static com.butaca.provider.domain.Movement.CHARGE;
import static com.butaca.provider.domain.Movement.HOLD;
import static com.butaca.provider.domain.Movement.REFUND;
import static com.butaca.provider.domain.Movement.RELEASE;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class PaymentTest {

    @Test
    void authorizesOnlyKnownTokens() {
        assertThat(payment("tok_ok").refusalOf(OperationType.AUTHORIZE)).isEmpty();
        assertThat(payment("tok_other").refusalOf(OperationType.AUTHORIZE)).contains(UNKNOWN_TOKEN);
    }

    @Test
    void endsAHoldOnce() {
        for (var type : Set.of(OperationType.CAPTURE, OperationType.VOID)) {
            assertThat(payment("tok_ok").refusalOf(type)).contains(NOT_AUTHORIZED);
            assertThat(payment("tok_ok", HOLD).refusalOf(type)).isEmpty();
            assertThat(payment("tok_ok", HOLD, CHARGE).refusalOf(type)).contains(ALREADY_CAPTURED);
            assertThat(payment("tok_ok", HOLD, CHARGE, REFUND).refusalOf(type)).contains(ALREADY_CAPTURED);
            assertThat(payment("tok_ok", HOLD, RELEASE).refusalOf(type)).contains(ALREADY_VOIDED);
        }
    }

    @Test
    void refundsAChargeOnce() {
        assertThat(payment("tok_ok", HOLD).refusalOf(OperationType.REFUND)).contains(NOT_CAPTURED);
        assertThat(payment("tok_ok", HOLD, RELEASE).refusalOf(OperationType.REFUND))
                .contains(NOT_CAPTURED);
        assertThat(payment("tok_ok", HOLD, CHARGE).refusalOf(OperationType.REFUND))
                .isEmpty();
        assertThat(payment("tok_ok", HOLD, CHARGE, REFUND).refusalOf(OperationType.REFUND))
                .contains(ALREADY_REFUNDED);
    }

    /** What already happened explains more than the card does. */
    @Test
    void theIssuerDeclinesOnlyWhatIsPossible() {
        assertThat(payment("tok_capture_decline", HOLD).refusalOf(OperationType.CAPTURE))
                .contains(DECLINED_BY_ISSUER);
        assertThat(payment("tok_capture_decline", HOLD, RELEASE).refusalOf(OperationType.CAPTURE))
                .contains(ALREADY_VOIDED);
    }

    private static Payment payment(String token, Movement... movements) {
        return new Payment(new Purchase("order-1", 100, "ARS", new PaymentToken(token)), Set.of(movements));
    }
}
