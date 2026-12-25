package com.butaca.provider.infrastructure.http;

import com.butaca.provider.application.HandleRequest;
import com.butaca.provider.application.OperationRequest;
import com.butaca.provider.application.OperationRequest.Authorize;
import com.butaca.provider.application.OperationRequest.Capture;
import com.butaca.provider.application.OperationRequest.Refund;
import com.butaca.provider.application.OperationRequest.Void;
import com.butaca.provider.application.Operations;
import com.butaca.provider.application.Reply.Answered;
import com.butaca.provider.application.Reply.AnsweredSlowly;
import com.butaca.provider.application.Reply.KeyReused;
import com.butaca.provider.application.Reply.NeverAnswered;
import com.butaca.provider.application.Reply.UnknownAuthorization;
import com.butaca.provider.application.SimulatorProperties;
import com.butaca.provider.domain.Operation;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;

@RestController
@RequestMapping("/v1")
class OperationController {

    private static final String KEY = "Idempotency-Key";

    private final HandleRequest handleRequest;
    private final Operations operations;
    private final TaskScheduler scheduler;
    private final SimulatorProperties properties;

    OperationController(
            HandleRequest handleRequest,
            Operations operations,
            TaskScheduler scheduler,
            SimulatorProperties properties) {
        this.handleRequest = handleRequest;
        this.operations = operations;
        this.scheduler = scheduler;
        this.properties = properties;
    }

    @PostMapping("/authorizations")
    DeferredResult<OperationDetails> authorize(
            @RequestHeader(KEY) UUID key, @Valid @RequestBody AuthorizationRequest request) {
        return answer(new Authorize(key, request.purchase()));
    }

    @PostMapping("/authorizations/{authorizationId}/capture")
    DeferredResult<OperationDetails> capture(@RequestHeader(KEY) UUID key, @PathVariable UUID authorizationId) {
        return answer(new Capture(key, authorizationId));
    }

    @PostMapping("/authorizations/{authorizationId}/void")
    DeferredResult<OperationDetails> voidHold(@RequestHeader(KEY) UUID key, @PathVariable UUID authorizationId) {
        return answer(new Void(key, authorizationId));
    }

    @PostMapping("/authorizations/{authorizationId}/refund")
    DeferredResult<OperationDetails> refund(@RequestHeader(KEY) UUID key, @PathVariable UUID authorizationId) {
        return answer(new Refund(key, authorizationId));
    }

    @GetMapping("/operations/{key}")
    OperationDetails getOperation(@PathVariable UUID key) {
        return operations
                .find(key)
                .map(processed -> OperationDetails.of(processed.operation()))
                .orElseThrow(ProviderProblem.OPERATION_NOT_FOUND::exception);
    }

    /** A result that nobody completes is a request without an answer: the client gives up by itself. */
    private DeferredResult<OperationDetails> answer(OperationRequest request) {
        var answer = new DeferredResult<OperationDetails>();
        switch (handleRequest.handle(request)) {
            case Answered(Operation operation) -> answer.setResult(OperationDetails.of(operation));
            case AnsweredSlowly(Operation operation) ->
                scheduler.schedule(
                        () -> answer.setResult(OperationDetails.of(operation)),
                        scheduler.getClock().instant().plus(properties.slowAnswer()));
            case NeverAnswered() -> {}
            case KeyReused() -> throw ProviderProblem.IDEMPOTENCY_KEY_REUSED.exception();
            case UnknownAuthorization() -> throw ProviderProblem.AUTHORIZATION_NOT_FOUND.exception();
        }
        return answer;
    }
}
