package com.butaca.provider.application;

import com.butaca.provider.application.OperationRequest.Authorize;
import com.butaca.provider.application.OperationRequest.FollowUp;
import com.butaca.provider.domain.DeclineReason;
import com.butaca.provider.domain.Operation;
import com.butaca.provider.domain.Payment;
import com.butaca.provider.domain.PaymentToken;
import com.butaca.provider.domain.Purchase;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The operations of the provider and the authorizations they belong to. */
public interface Operations {

    Optional<ProcessedOperation> find(UUID key);

    Optional<PaymentToken> findToken(UUID authorizationId);

    /** Until the transaction ends, no other operation can change this payment. */
    Optional<Payment> lockPayment(UUID authorizationId);

    /**
     * Adds the authorization and its operation. Empty if the key already has an operation.
     *
     * @param reason null if it is approved
     */
    Optional<Operation> add(Authorize request, @Nullable DeclineReason reason);

    /** The same for an operation on an authorization that exists. */
    Optional<Operation> add(FollowUp request, @Nullable DeclineReason reason);

    /**
     * Remembers that the first request with this key gets no answer. False if it was already
     * remembered, or if the key already has an operation.
     */
    boolean rememberUnanswered(UUID key);

    record ProcessedOperation(Operation operation, Purchase purchase) {

        boolean isFor(OperationRequest request) {
            return switch (request) {
                case Authorize authorize ->
                    operation.type() == authorize.type() && purchase.equals(authorize.purchase());
                case FollowUp followUp ->
                    operation.type() == followUp.type()
                            && operation.authorizationId().equals(followUp.authorizationId());
            };
        }
    }
}
