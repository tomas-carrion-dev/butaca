package com.butaca.core.booking.infrastructure.http;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The request has seats or a quantity. With both, or with none, nobody knows what to reserve. */
@Constraint(validatedBy = SeatsOrQuantity.Validator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@interface SeatsOrQuantity {

    String message() default "exactly one of quantity and seatIds is required";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<SeatsOrQuantity, PlaceHoldRequest> {

        @Override
        public boolean isValid(PlaceHoldRequest request, ConstraintValidatorContext context) {
            boolean hasQuantity = request.quantity() != null;
            boolean hasSeats = request.seatIds() != null;
            if (hasQuantity != hasSeats) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                    .addPropertyNode("quantity")
                    .addConstraintViolation();
            return false;
        }
    }
}
