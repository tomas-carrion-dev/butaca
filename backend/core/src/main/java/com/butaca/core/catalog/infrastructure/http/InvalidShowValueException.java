package com.butaca.core.catalog.infrastructure.http;

/** Takes an invalid value from a controller to {@link CatalogErrorHandler}. It never leaves this package. */
class InvalidShowValueException extends RuntimeException {

    private final String field;
    private final String problem;

    InvalidShowValueException(String field, String problem) {
        // Without a stack trace: it is an expected answer, and nobody reads where it comes from
        super(field + " " + problem, null, false, false);
        this.field = field;
        this.problem = problem;
    }

    String field() {
        return field;
    }

    String problem() {
        return problem;
    }
}
