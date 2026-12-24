package com.butaca.core.catalog.infrastructure.http;

import com.butaca.core.catalog.infrastructure.http.CreateShowRequest.NumberedSectionRequest;
import com.butaca.core.catalog.infrastructure.http.CreateShowRequest.SeatRowRequest;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The show can be sold: its currency exists as money, it has sections and its seats fit in one
 * message. These rules look at more than one field, so they need every field to be valid first.
 */
@Constraint(validatedBy = SellableShow.Validator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@interface SellableShow {

    int MAX_NUMBERED_SEATS = 5_000;

    String message() default "cannot be sold";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<SellableShow, CreateShowRequest> {

        @Override
        public boolean isValid(CreateShowRequest show, ConstraintValidatorContext context) {
            context.disableDefaultConstraintViolation();
            if (show.currency().getDefaultFractionDigits() < 0) {
                return reject(context, "currency", "must be a currency to pay with");
            }
            if (show.numberedSections().isEmpty()
                    && show.generalAdmissionSections().isEmpty()) {
                return reject(context, "numberedSections", "a show needs at least one section");
            }
            if (numberedSeats(show) > MAX_NUMBERED_SEATS) {
                return reject(
                        context, "numberedSections", "must not add up to more than " + MAX_NUMBERED_SEATS + " seats");
            }
            return true;
        }

        private static int numberedSeats(CreateShowRequest show) {
            return show.numberedSections().stream()
                    .map(NumberedSectionRequest::rows)
                    .flatMap(rows -> rows.stream().map(SeatRowRequest::seatCount))
                    .mapToInt(Integer::intValue)
                    .sum();
        }

        private static boolean reject(ConstraintValidatorContext context, String field, String message) {
            context.buildConstraintViolationWithTemplate(message)
                    .addPropertyNode(field)
                    .addConstraintViolation();
            return false;
        }
    }
}
