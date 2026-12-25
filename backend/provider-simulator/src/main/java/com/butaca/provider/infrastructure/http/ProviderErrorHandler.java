package com.butaca.provider.infrastructure.http;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every error into Problem Details. */
@RestControllerAdvice
class ProviderErrorHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ProviderErrorHandler.class);

    /** The answer says nothing about the cause, which is only in the log. */
    @ExceptionHandler
    ProblemDetail handleUnexpected(Exception exception) {
        LOG.error("Unexpected error in a request", exception);
        return ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
