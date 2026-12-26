package com.butaca.core.ticketing.infrastructure.http;

import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.TicketingProblem;

/** Takes a problem from a controller to {@link TicketingErrorHandler}. It never leaves this package. */
class TicketingProblemException extends RuntimeException {

    private final TicketingProblem problem;

    TicketingProblemException(TicketingProblem problem) {
        // Without a stack trace: it is an expected answer, and nobody reads where it comes from
        super(problem.toString(), null, false, false);
        this.problem = problem;
    }

    TicketingProblem problem() {
        return problem;
    }
}
