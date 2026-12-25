package com.butaca.core.payments.application;

import com.butaca.core.payments.domain.ProviderAnswer;
import java.util.Optional;
import java.util.UUID;

/** Port: the company that moves the money. It never repeats a call by itself: the reconciliation does. */
public interface PaymentProvider {

    ProviderAnswer send(ProviderRequest request);

    /**
     * What the provider answered to a request sent before. It says nothing about this question, so
     * without a connection it is unknown and never "not sent".
     *
     * @return empty if the provider does not know the key, because it has not processed it yet or never will
     */
    Optional<ProviderAnswer> find(UUID key);
}
