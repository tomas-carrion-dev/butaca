package com.butaca.core.booking.infrastructure.http;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The errors of Booking that a client can act on, told apart by their type. */
final class BookingProblems {

    private BookingProblems() {}

    /** A problem that a controller can throw in a {@link BookingProblemException}. */
    interface BookingProblem {

        int status();
    }

    /** The same JSON as the general validation problem, which modules cannot use. */
    record InvalidFieldProblem(String type, String title, int status, List<InvalidField> errors)
            implements BookingProblem {

        InvalidFieldProblem(String field, String message) {
            this("/problems/validation-failed", "Validation failed", 422, List.of(new InvalidField(field, message)));
        }

        record InvalidField(String field, String message) {}
    }

    record NotEnoughStockProblem(
            @Schema(allowableValues = TYPE) String type, String title, int status) implements BookingProblem {

        static final String TYPE = "/problems/not-enough-stock";

        NotEnoughStockProblem() {
            this(TYPE, "The section has fewer places than requested", 409);
        }
    }

    /** @param seatIds the requested seats that someone else has */
    record SeatsUnavailableProblem(
            @Schema(allowableValues = TYPE) String type, String title, int status, List<UUID> seatIds)
            implements BookingProblem {

        static final String TYPE = "/problems/seats-unavailable";

        SeatsUnavailableProblem(List<UUID> seatIds) {
            this(TYPE, "Some seats are taken", 409, List.copyOf(seatIds));
        }
    }

    /** @param salesOpenAt when the sale opens, always in the future */
    record ShowNotOnSaleProblem(
            @Schema(allowableValues = TYPE) String type, String title, int status, Instant salesOpenAt)
            implements BookingProblem {

        static final String TYPE = "/problems/show-not-on-sale";

        ShowNotOnSaleProblem(Instant salesOpenAt) {
            this(TYPE, "The sale has not opened yet", 409, salesOpenAt);
        }
    }

    record SalesClosedProblem(
            @Schema(allowableValues = TYPE) String type, String title, int status) implements BookingProblem {

        static final String TYPE = "/problems/sales-closed";

        SalesClosedProblem() {
            this(TYPE, "The sale is closed", 409);
        }
    }

    record PurchaseLimitExceededProblem(
            @Schema(allowableValues = TYPE) String type,
            String title,
            int status,
            int maxTicketsPerBuyer,
            int remaining)
            implements BookingProblem {

        static final String TYPE = "/problems/purchase-limit-exceeded";

        PurchaseLimitExceededProblem(int maxTicketsPerBuyer, int remaining) {
            this(TYPE, "Too many tickets for one buyer", 422, maxTicketsPerBuyer, remaining);
        }
    }

    record HoldExpiredProblem(
            @Schema(allowableValues = TYPE) String type, String title, int status) implements BookingProblem {

        static final String TYPE = "/problems/hold-expired";

        HoldExpiredProblem() {
            this(TYPE, "The hold expired", 409);
        }
    }

    record HoldNotActiveProblem(
            @Schema(allowableValues = TYPE) String type, String title, int status) implements BookingProblem {

        static final String TYPE = "/problems/hold-not-active";

        HoldNotActiveProblem() {
            this(TYPE, "The hold is no longer active", 409);
        }
    }

    record IdempotencyKeyReusedProblem(
            @Schema(allowableValues = TYPE) String type, String title, int status) implements BookingProblem {

        static final String TYPE = "/problems/idempotency-key-reused";

        IdempotencyKeyReusedProblem() {
            this(TYPE, "The key was used with another content", 422);
        }
    }

    /** The first request with this key has not finished. The answer carries {@code Retry-After}. */
    record RequestInProgressProblem(
            @Schema(allowableValues = TYPE) String type, String title, int status) implements BookingProblem {

        static final String TYPE = "/problems/request-in-progress";

        RequestInProgressProblem() {
            this(TYPE, "The same request is in progress", 409);
        }
    }
}
