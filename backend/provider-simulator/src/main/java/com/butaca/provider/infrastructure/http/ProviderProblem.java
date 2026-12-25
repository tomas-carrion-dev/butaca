package com.butaca.provider.infrastructure.http;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** The errors that a merchant can act on, told apart by their type. */
enum ProviderProblem {
    IDEMPOTENCY_KEY_REUSED(
            HttpStatus.UNPROCESSABLE_CONTENT, "idempotency-key-reused", "The key was used with another content"),
    AUTHORIZATION_NOT_FOUND(HttpStatus.NOT_FOUND, "authorization-not-found", "The authorization does not exist"),
    OPERATION_NOT_FOUND(HttpStatus.NOT_FOUND, "operation-not-found", "No operation was processed with this key");

    private final HttpStatus status;
    private final String type;
    private final String title;

    ProviderProblem(HttpStatus status, String type, String title) {
        this.status = status;
        this.type = type;
        this.title = title;
    }

    ErrorResponseException exception() {
        var problem = ProblemDetail.forStatus(status);
        problem.setType(URI.create("/problems/" + type));
        problem.setTitle(title);
        return new ErrorResponseException(status, problem, null);
    }
}
