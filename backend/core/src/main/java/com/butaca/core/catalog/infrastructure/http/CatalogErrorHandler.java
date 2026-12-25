package com.butaca.core.catalog.infrastructure.http;

import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Goes first: the general handler accepts any exception, and would answer 500. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class CatalogErrorHandler {

    @ExceptionHandler
    ResponseEntity<InvalidShowProblem> handle(InvalidShowValueException exception) {
        return ResponseEntity.unprocessableContent()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(new InvalidShowProblem(exception.field(), exception.problem()));
    }

    /** The same JSON as the general validation problem, which modules cannot use. */
    record InvalidShowProblem(String type, String title, int status, List<InvalidShowField> errors) {

        InvalidShowProblem(String field, String message) {
            this(
                    "/problems/validation-failed",
                    "Validation failed",
                    422,
                    List.of(new InvalidShowField(field, message)));
        }

        record InvalidShowField(String field, String message) {}
    }
}
