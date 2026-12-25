package com.butaca.core.payments.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.butaca.core.payments.application.ProviderRequest.Authorize;
import com.butaca.core.payments.application.ProviderRequest.FollowUp;
import com.butaca.core.payments.domain.Operation;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProviderRequestTest {

    private static final UUID ID = new UUID(0, 1);

    @Test
    void anAuthorizationIsNotAFollowUp() {
        assertThatIllegalArgumentException().isThrownBy(() -> new FollowUp(ID, Operation.AUTHORIZE, ID));
    }

    @Test
    void theTokenIsNotInTheText() {
        var purchase = new Purchase(new OrderId(ID), new Money(4500, Currency.getInstance("EUR")), "tok_secret");

        assertThat(new Authorize(ID, purchase).toString())
                .contains("minorUnits=4500")
                .doesNotContain("tok_secret");
    }
}
