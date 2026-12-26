package com.butaca.core.payments.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.payments.domain.ProviderAnswer.Approved;
import com.butaca.core.payments.domain.ProviderAnswer.Declined;
import com.butaca.core.payments.domain.ProviderAnswer.Invalid;
import com.butaca.core.payments.domain.ProviderAnswer.NotProcessed;
import com.butaca.core.payments.domain.ProviderAnswer.NotSent;
import com.butaca.core.payments.domain.ProviderAnswer.Unexpected;
import com.butaca.core.payments.domain.ProviderAnswer.Unknown;
import com.butaca.core.payments.domain.Verdict.Alarming;
import com.butaca.core.payments.domain.Verdict.Settled;
import com.butaca.core.payments.domain.Verdict.Unresolved;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class OperationTest {

    private static final Verdict APPROVED = new Settled(Outcome.APPROVED);
    private static final Verdict DECLINED = new Settled(Outcome.DECLINED);
    private static final Verdict NOT_PROCESSED = new Settled(Outcome.NOT_PROCESSED);

    @ParameterizedTest
    @EnumSource
    void anApprovalIsDefiniteAndSilenceIsNot(Operation operation) {
        assertThat(operation.verdictOn(new Approved(new UUID(0, 1)))).isEqualTo(APPROVED);
        assertThat(operation.verdictOn(new Unknown())).isEqualTo(new Unresolved());
        assertThat(operation.verdictOn(new Unexpected("strange"))).isEqualTo(new Alarming("strange"));
    }

    @Test
    void anAuthorizationCanEndWithoutBeingProcessed() {
        assertThat(Operation.AUTHORIZE.verdictOn(new Declined())).isEqualTo(DECLINED);
        assertThat(Operation.AUTHORIZE.verdictOn(new Invalid())).isEqualTo(DECLINED);
        assertThat(Operation.AUTHORIZE.verdictOn(new NotSent())).isEqualTo(NOT_PROCESSED);
        assertThat(Operation.AUTHORIZE.verdictOn(new NotProcessed())).isEqualTo(NOT_PROCESSED);
    }

    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "AUTHORIZE")
    void theRestIsRepeatedUntilItIsProcessed(Operation operation) {
        assertThat(operation.verdictOn(new NotSent())).isEqualTo(new Unresolved());
        assertThat(operation.verdictOn(new NotProcessed())).isEqualTo(new Unresolved());
        assertThat(operation.verdictOn(new Invalid())).isInstanceOf(Alarming.class);
    }

    @Test
    void onlyACaptureCanBeDeclined() {
        assertThat(Operation.CAPTURE.verdictOn(new Declined())).isEqualTo(DECLINED);
        assertThat(Operation.VOID.verdictOn(new Declined())).isInstanceOf(Alarming.class);
        assertThat(Operation.REFUND.verdictOn(new Declined())).isInstanceOf(Alarming.class);
    }
}
