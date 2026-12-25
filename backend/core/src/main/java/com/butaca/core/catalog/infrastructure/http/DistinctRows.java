package com.butaca.core.catalog.infrastructure.http;

import com.butaca.core.catalog.infrastructure.http.CreateShowRequest.SeatRowRequest;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Each row of a section has its own label. Otherwise two seats could have the same row and number. */
@Constraint(validatedBy = DistinctRows.Validator.class)
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@interface DistinctRows {

    String message() default "must not repeat a label";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<DistinctRows, List<SeatRowRequest>> {

        /** Other constraints report the values that are missing. */
        @Override
        public boolean isValid(@Nullable List<SeatRowRequest> rows, ConstraintValidatorContext context) {
            return rows == null
                    || rows.stream()
                            .filter(Objects::nonNull)
                            .map(SeatRowRequest::label)
                            .filter(Objects::nonNull)
                            .allMatch(new HashSet<>()::add);
        }
    }
}
