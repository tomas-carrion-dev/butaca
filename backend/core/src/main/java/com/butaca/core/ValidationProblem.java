package com.butaca.core;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** The request can be read, but some of its values are not valid. */
record ValidationProblem(
        @Schema(allowableValues = TYPE) String type, String title, int status, List<InvalidField> errors) {

    static final String TYPE = "/problems/validation-failed";

    ValidationProblem(List<InvalidField> errors) {
        this(TYPE, "Validation failed", 422, List.copyOf(errors));
    }

    record InvalidField(String field, String message) {}
}
