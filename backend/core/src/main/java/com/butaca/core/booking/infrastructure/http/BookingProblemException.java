package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.infrastructure.http.BookingProblems.BookingProblem;

/** Takes a problem from a controller to {@link BookingErrorHandler}. It never leaves this package. */
class BookingProblemException extends RuntimeException {

    private final BookingProblem problem;

    BookingProblemException(BookingProblem problem) {
        // Without a stack trace: it is an expected answer, and nobody reads where it comes from
        super(problem.toString(), null, false, false);
        this.problem = problem;
    }

    BookingProblem problem() {
        return problem;
    }
}
