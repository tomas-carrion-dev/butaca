package com.butaca.core.payments.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.Outcome;
import com.butaca.core.payments.domain.PaymentStatus;
import com.butaca.core.payments.domain.ProviderAnswer.Approved;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionOperations;

/** With only one turn, a command that kept it would stop every payment. */
@ExtendWith(OutputCaptureExtension.class)
class FulfilCommandTest {

    private static final Duration LIMIT = Duration.ofSeconds(5);
    private static final String TOKEN = "tok_secret";
    private static final PaymentOrder ORDER =
            new PaymentOrder(new OrderId(UUID.randomUUID()), new ShowId(UUID.randomUUID()), UUID.randomUUID());
    private static final Purchase PURCHASE =
            new Purchase(ORDER.id(), new Money(4500, Currency.getInstance("EUR")), TOKEN);
    private static final UUID KEY = UUID.randomUUID();

    private final PaymentsProperties properties = new PaymentsProperties(
            URI.create("http://localhost:8092"), LIMIT, LIMIT, 1, LIMIT, LIMIT, LIMIT, LIMIT, LIMIT);
    private final Payments payments = mock();
    private final PaymentProvider provider = mock();
    private final ProviderTurns turns = new ProviderTurns(properties);

    @AfterEach
    void theTurnIsFree() {
        assertTimeoutPreemptively(LIMIT, turns::take);
    }

    @Test
    void aFailureToSaveGoesUp() {
        when(payments.createToAuthorize(any(), any())).thenThrow(new IllegalStateException("Fails on purpose"));

        assertThatIllegalStateException()
                .isThrownBy(() -> fulfil(FulfilCommandTest::onAnotherThread).authorize(ORDER, PURCHASE))
                .withMessage("Fails on purpose");
    }

    @Test
    void aRepeatedCommandHasNothingToCall() {
        when(payments.createToAuthorize(any(), any())).thenReturn(Optional.empty());

        fulfil(_ -> {
                    throw new AssertionError("There is nothing to call");
                })
                .authorize(ORDER, PURCHASE);
    }

    /** The attempt is saved, so the command counts as handled and the reconciliation ends it. */
    @Test
    void anApplicationThatStopsDoesNotTakeTheCall(CapturedOutput output) {
        saveTheAttempt();

        fulfil(_ -> {
                    throw new RejectedExecutionException(TOKEN);
                })
                .authorize(ORDER, PURCHASE);

        assertThat(output.getAll())
                .contains("WARN", "Attempt " + KEY + " was not sent")
                .doesNotContain(TOKEN);
    }

    @Test
    void aCallThatFailsIsReportedWithoutItsText(CapturedOutput output) {
        saveTheAttempt();
        when(provider.send(any())).thenThrow(new IllegalStateException(TOKEN));

        fulfil(FulfilCommandTest::onAnotherThread).authorize(ORDER, PURCHASE);

        assertThat(output.getAll())
                .contains("WARN", "Attempt " + KEY + " did not end")
                .doesNotContain(TOKEN);
    }

    /** The void arrived during the authorization, and its call is the one that fails. */
    @Test
    void theAttemptThatFailsIsTheOneReported(CapturedOutput output) {
        saveTheAttempt();
        var voidKey = UUID.randomUUID();
        when(payments.lockByAttempt(KEY)).thenReturn(payment(PaymentStatus.VOID_REQUESTED));
        when(payments.resolve(KEY, Outcome.APPROVED)).thenReturn(true);
        when(payments.startAttempt(any(), eq(Operation.VOID))).thenReturn(voidKey);
        when(provider.send(any()))
                .thenReturn(new Approved(UUID.randomUUID()))
                .thenThrow(new IllegalStateException("Fails on purpose"));

        fulfil(FulfilCommandTest::onAnotherThread).authorize(ORDER, PURCHASE);

        assertThat(output.getAll())
                .contains("Attempt " + voidKey + " did not end")
                .doesNotContain(KEY.toString());
    }

    @Test
    void aCallThatEndsWithAnErrorGivesItsTurnBack() {
        saveTheAttempt();
        when(provider.send(any())).thenThrow(new StackOverflowError());

        fulfil(FulfilCommandTest::onAnotherThread).authorize(ORDER, PURCHASE);
    }

    private void saveTheAttempt() {
        var payment = payment(PaymentStatus.AUTHORIZING);
        when(payments.createToAuthorize(any(), any())).thenReturn(Optional.of(payment));
        when(payments.startAttempt(payment, Operation.AUTHORIZE)).thenReturn(KEY);
    }

    private static Payment payment(PaymentStatus status) {
        return new Payment(UUID.randomUUID(), ORDER.id(), ORDER.correlationId(), status, null);
    }

    private FulfilCommand fulfil(Executor calls) {
        var takeStep = new TakeStep(payments, mock());
        var askProvider = new AskProvider(
                provider,
                new RecordAnswer(payments, takeStep, properties),
                TransactionOperations.withoutTransaction(),
                new DispatchDeadline(Clock.systemUTC(), properties));
        return new FulfilCommand(payments, takeStep, new CallInTurn(askProvider, turns, calls));
    }

    /** Waits for it, so the test sees how it ended. */
    private static void onAnotherThread(Runnable call) {
        var thread = Thread.ofVirtual().uncaughtExceptionHandler((_, _) -> {}).start(call);
        try {
            thread.join();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
