package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.infrastructure.http.BookingProblems.BookingProblem;

/** Takes a problem from a controller to {@link BookingErrorHandler}. It never leaves this package. */
class BookingProblemException extends RuntimeException {

    private final BookingProblem problem;

    BookingProblemException(BookingProblem problem) {
        super(problem.toString());
        this.problem = problem;
    }

    BookingProblem problem() {
        return problem;
    }
}
