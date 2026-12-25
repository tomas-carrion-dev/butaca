package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.infrastructure.http.BookingProblems.BookingProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.RequestInProgressProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Goes first: the general handler accepts any exception, and would answer 500. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class BookingErrorHandler {

    private static final String SECONDS_TO_RETRY = "1";

    @ExceptionHandler
    ResponseEntity<BookingProblem> handle(BookingProblemException exception) {
        BookingProblem problem = exception.problem();
        var response = ResponseEntity.status(problem.status()).contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (problem instanceof RequestInProgressProblem) {
            response.header(HttpHeaders.RETRY_AFTER, SECONDS_TO_RETRY);
        }
        return response.body(problem);
    }
}
