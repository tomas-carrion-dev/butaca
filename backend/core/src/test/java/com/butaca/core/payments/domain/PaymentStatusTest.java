package com.butaca.core.payments.domain;

import static com.butaca.core.payments.domain.PaymentStatus.AUTHORIZED;
import static com.butaca.core.payments.domain.PaymentStatus.AUTHORIZING;
import static com.butaca.core.payments.domain.PaymentStatus.CAPTURED;
import static com.butaca.core.payments.domain.PaymentStatus.CAPTURE_FAILED;
import static com.butaca.core.payments.domain.PaymentStatus.CAPTURING;
import static com.butaca.core.payments.domain.PaymentStatus.DECLINED;
import static com.butaca.core.payments.domain.PaymentStatus.REFUNDED;
import static com.butaca.core.payments.domain.PaymentStatus.REFUNDING;
import static com.butaca.core.payments.domain.PaymentStatus.UNAVAILABLE;
import static com.butaca.core.payments.domain.PaymentStatus.VOIDED;
import static com.butaca.core.payments.domain.PaymentStatus.VOIDING;
import static com.butaca.core.payments.domain.PaymentStatus.VOID_REQUESTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.butaca.core.payments.domain.NextStep.Finish;
import com.butaca.core.payments.domain.NextStep.Impossible;
import com.butaca.core.payments.domain.NextStep.Repeated;
import com.butaca.core.payments.domain.NextStep.Request;
import com.butaca.core.payments.domain.NextStep.Wait;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PaymentStatusTest {

    @ParameterizedTest
    @EnumSource
    void onlyAnAuthorizedPaymentIsCaptured(PaymentStatus status) {
        assertThat(status.capture())
                .isEqualTo(status == AUTHORIZED ? new Request(CAPTURING, Operation.CAPTURE) : new Impossible());
    }

    @ParameterizedTest
    @EnumSource
    void onlyACapturedPaymentIsRefunded(PaymentStatus status) {
        assertThat(status.refund())
                .isEqualTo(status == CAPTURED ? new Request(REFUNDING, Operation.REFUND) : new Impossible());
    }

    @ParameterizedTest
    @EnumSource
    void aVoidDependsOnWhatWasReserved(PaymentStatus status) {
        NextStep expected = switch (status) {
            case AUTHORIZING -> new Wait(VOID_REQUESTED);
            case AUTHORIZED, CAPTURE_FAILED -> new Request(VOIDING, Operation.VOID);
            case DECLINED, UNAVAILABLE -> new Finish(VOIDED, PaymentResult.VOIDED);
            case VOID_REQUESTED, VOIDING, VOIDED -> new Repeated();
            case CAPTURING, CAPTURED, REFUNDING, REFUNDED -> new Impossible();
        };
        assertThat(status.voidPayment()).isEqualTo(expected);
    }

    @Test
    void anAuthorizationEndsInThreeWays() {
        assertThat(AUTHORIZING.after(Outcome.APPROVED)).isEqualTo(new Finish(AUTHORIZED, PaymentResult.AUTHORIZED));
        assertThat(AUTHORIZING.after(Outcome.DECLINED)).isEqualTo(new Finish(DECLINED, PaymentResult.DECLINED));
        assertThat(AUTHORIZING.after(Outcome.NOT_PROCESSED))
                .isEqualTo(new Finish(UNAVAILABLE, PaymentResult.UNAVAILABLE));
    }

    @Test
    void aRequestedVoidOnlyNeedsTheProviderIfThereAreFunds() {
        assertThat(VOID_REQUESTED.after(Outcome.APPROVED)).isEqualTo(new Request(VOIDING, Operation.VOID));
        assertThat(VOID_REQUESTED.after(Outcome.DECLINED)).isEqualTo(new Finish(VOIDED, PaymentResult.VOIDED));
        assertThat(VOID_REQUESTED.after(Outcome.NOT_PROCESSED)).isEqualTo(new Finish(VOIDED, PaymentResult.VOIDED));
    }

    @Test
    void theOtherOperationsEnd() {
        assertThat(CAPTURING.after(Outcome.APPROVED)).isEqualTo(new Finish(CAPTURED, PaymentResult.CAPTURED));
        assertThat(CAPTURING.after(Outcome.DECLINED))
                .isEqualTo(new Finish(CAPTURE_FAILED, PaymentResult.CAPTURE_FAILED));
        assertThat(VOIDING.after(Outcome.APPROVED)).isEqualTo(new Finish(VOIDED, PaymentResult.VOIDED));
        assertThat(REFUNDING.after(Outcome.APPROVED)).isEqualTo(new Finish(REFUNDED, PaymentResult.REFUNDED));
    }

    @Test
    void nobodySaysThatTheMoneyWentBackWithoutAnApproval() {
        for (Outcome outcome : List.of(Outcome.DECLINED, Outcome.NOT_PROCESSED)) {
            assertThatIllegalStateException().isThrownBy(() -> VOIDING.after(outcome));
            assertThatIllegalStateException().isThrownBy(() -> REFUNDING.after(outcome));
        }
        assertThatIllegalStateException().isThrownBy(() -> CAPTURING.after(Outcome.NOT_PROCESSED));
    }

    @ParameterizedTest
    @EnumSource(
            names = {"AUTHORIZING", "VOID_REQUESTED", "CAPTURING", "VOIDING", "REFUNDING"},
            mode = EnumSource.Mode.EXCLUDE)
    void theRestWaitForNoAnswer(PaymentStatus status) {
        assertThatIllegalStateException().isThrownBy(() -> status.after(Outcome.APPROVED));
    }
}
