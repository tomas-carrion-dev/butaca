package com.butaca.provider.application;

import com.butaca.provider.application.OperationRequest.Authorize;
import com.butaca.provider.application.OperationRequest.FollowUp;
import com.butaca.provider.application.Reply.Answered;
import com.butaca.provider.application.Reply.KeyReused;
import com.butaca.provider.application.Reply.UnknownAuthorization;
import com.butaca.provider.domain.Operation;
import com.butaca.provider.domain.Payment;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Processes each key once. The operation and its movement are saved together. */
@Service
public class ProcessOperation {

    private final Operations operations;
    private final Ledger ledger;

    ProcessOperation(Operations operations, Ledger ledger) {
        this.operations = operations;
        this.ledger = ledger;
    }

    @Transactional
    public Reply process(OperationRequest request) {
        return switch (request) {
            case Authorize authorize -> authorize(authorize);
            case FollowUp followUp ->
                operations
                        .lockPayment(followUp.authorizationId())
                        .map(payment -> followUp(followUp, payment))
                        .orElseGet(UnknownAuthorization::new);
        };
    }

    private Reply authorize(Authorize request) {
        var payment = new Payment(request.purchase(), Set.of());
        var reason = payment.refusalOf(request.type()).orElse(null);
        return finish(request, operations.add(request, reason));
    }

    private Reply followUp(FollowUp request, Payment payment) {
        var reason = payment.refusalOf(request.type()).orElse(null);
        return finish(request, operations.add(request, reason));
    }

    /** Without a new operation, the key was already used: its first result is the answer. */
    private Reply finish(OperationRequest request, Optional<Operation> added) {
        if (added.isEmpty()) {
            return operations
                    .find(request.key())
                    .filter(earlier -> earlier.isFor(request))
                    .<Reply>map(earlier -> new Answered(earlier.operation()))
                    .orElseGet(KeyReused::new);
        }
        var operation = added.get();
        if (operation.isApproved()) {
            ledger.add(operation);
        }
        return new Answered(operation);
    }
}
