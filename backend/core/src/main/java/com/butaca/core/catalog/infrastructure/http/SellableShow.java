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
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The show can be sold: its currency exists as money, it has sections, its seats fit in one
 * message and its sale opens before it starts. Any value can still be missing here, because fields are checked in no fixed order. Their
 * own constraints report that.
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
            boolean valid = true;
            if (show.currency() != null && show.currency().getDefaultFractionDigits() < 0) {
                valid = reject(context, "currency", "must be a currency to pay with");
            }
            if (isEmpty(show.numberedSections()) && isEmpty(show.generalAdmissionSections())) {
                valid = reject(context, "numberedSections", "a show needs at least one section");
            }
            if (numberedSeats(show) > MAX_NUMBERED_SEATS) {
                valid = reject(
                        context, "numberedSections", "must not add up to more than " + MAX_NUMBERED_SEATS + " seats");
            }
            if (opensTooLate(show)) {
                context.buildConstraintViolationWithTemplate(SalesPolicyRequest.OPENS_TOO_LATE)
                        .addPropertyNode("salesPolicy")
                        .addPropertyNode("salesOpenAt")
                        .addConstraintViolation();
                valid = false;
            }
            return valid;
        }

        private static boolean opensTooLate(CreateShowRequest show) {
            return show.startsAt() != null
                    && show.salesPolicy() != null
                    && show.salesPolicy().salesOpenAt() != null
                    && !show.salesPolicy().salesOpenAt().isBefore(show.startsAt());
        }

        private static long numberedSeats(CreateShowRequest show) {
            return present(show.numberedSections())
                    .flatMap(section -> present(section.rows()))
                    .map(SeatRowRequest::seatCount)
                    .filter(Objects::nonNull)
                    .mapToLong(Integer::longValue)
                    .sum();
        }

        private static <T> Stream<T> present(@Nullable List<T> values) {
            return values == null ? Stream.empty() : values.stream().filter(Objects::nonNull);
        }

        private static boolean isEmpty(@Nullable List<?> values) {
            return values != null && values.isEmpty();
        }

        private static boolean reject(ConstraintValidatorContext context, String field, String message) {
            context.buildConstraintViolationWithTemplate(message)
                    .addPropertyNode(field)
                    .addConstraintViolation();
            return false;
        }
    }
}
