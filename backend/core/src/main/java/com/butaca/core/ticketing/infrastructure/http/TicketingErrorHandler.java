package com.butaca.core.ticketing.infrastructure.http;

import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.TicketingProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Goes first: the general handler accepts any exception, and would answer 500. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class TicketingErrorHandler {

    @ExceptionHandler
    ResponseEntity<TicketingProblem> handle(TicketingProblemException exception) {
        TicketingProblem problem = exception.problem();
        return ResponseEntity.status(problem.status())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }
}
