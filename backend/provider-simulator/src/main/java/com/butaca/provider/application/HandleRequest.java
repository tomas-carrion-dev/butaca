package com.butaca.provider.application;

import com.butaca.provider.application.OperationRequest.Authorize;
import com.butaca.provider.application.OperationRequest.FollowUp;
import com.butaca.provider.application.Reply.Answered;
import com.butaca.provider.application.Reply.AnsweredSlowly;
import com.butaca.provider.application.Reply.KeyReused;
import com.butaca.provider.application.Reply.NeverAnswered;
import com.butaca.provider.application.Reply.UnknownAuthorization;
import com.butaca.provider.domain.Behaviour;
import com.butaca.provider.domain.PaymentToken;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/** Treats a request as its token says, including the ways of failing. */
@Service
public class HandleRequest {

    private final ProcessOperation processOperation;
    private final Operations operations;
    private final TransactionOperations transaction;
    private final LateProcessing lateProcessing;

    HandleRequest(
            ProcessOperation processOperation,
            Operations operations,
            TransactionOperations transaction,
            LateProcessing lateProcessing) {
        this.processOperation = processOperation;
        this.operations = operations;
        this.transaction = transaction;
        this.lateProcessing = lateProcessing;
    }

    public Reply handle(OperationRequest request) {
        return tokenOf(request)
                .map(token -> handle(request, token.behaviourOf(request.type())))
                .orElseGet(() -> withoutAuthorization(request));
    }

    private Optional<PaymentToken> tokenOf(OperationRequest request) {
        return switch (request) {
            case Authorize authorize -> Optional.of(authorize.purchase().token());
            case FollowUp followUp -> operations.findToken(followUp.authorizationId());
        };
    }

    private Reply withoutAuthorization(OperationRequest request) {
        return operations.find(request.key()).isPresent() ? new KeyReused() : new UnknownAuthorization();
    }

    private Reply handle(OperationRequest request, Behaviour behaviour) {
        return switch (behaviour) {
            case APPROVE, DECLINE -> processOperation.process(request);
            case SLOW -> slowly(processOperation.process(request));
            case LATE -> processLate(request);
            case LOSE_ANSWER -> loseAnswer(request);
            case LOSE_REQUEST ->
                operations.rememberUnanswered(request.key()) ? new NeverAnswered() : processOperation.process(request);
        };
    }

    private static Reply slowly(Reply reply) {
        return reply instanceof Answered(var operation) ? new AnsweredSlowly(operation) : reply;
    }

    /** If the application stops before processing it, it is a lost request: the key stays free. */
    private Reply processLate(OperationRequest request) {
        if (!operations.rememberUnanswered(request.key())) {
            return processOperation.process(request);
        }
        lateProcessing.schedule(request);
        return new NeverAnswered();
    }

    /** In one transaction, or a stop in the middle would lose the request instead of the answer. */
    private Reply loseAnswer(OperationRequest request) {
        return transaction.execute(_ -> {
            boolean first = operations.rememberUnanswered(request.key());
            Reply reply = processOperation.process(request);
            return first && reply instanceof Answered ? new NeverAnswered() : reply;
        });
    }
}
