package com.butaca.core.booking.infrastructure.http;

import static com.butaca.core.booking.domain.OrderFailureReason.CAPTURE_FAILED;
import static com.butaca.core.booking.domain.OrderFailureReason.DEADLINE_PASSED;
import static com.butaca.core.booking.domain.OrderFailureReason.PAYMENT_DECLINED;
import static com.butaca.core.booking.domain.OrderFailureReason.PAYMENT_UNAVAILABLE;
import static com.butaca.core.booking.domain.OrderFailureReason.TICKETS_NOT_ISSUED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.booking.application.OrderReading;
import com.butaca.core.booking.domain.OrderState;
import com.butaca.core.booking.domain.OrderState.Authorizing;
import com.butaca.core.booking.domain.OrderState.Cancelled;
import com.butaca.core.booking.domain.OrderState.Capturing;
import com.butaca.core.booking.domain.OrderState.Completed;
import com.butaca.core.booking.domain.OrderState.Issuing;
import com.butaca.core.booking.domain.OrderState.Refunded;
import com.butaca.core.booking.domain.OrderState.Refunding;
import com.butaca.core.booking.domain.OrderState.Voiding;
import com.butaca.core.booking.infrastructure.http.BookingProblems.HoldExpiredProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.HoldNotActiveProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.IdempotencyKeyReusedProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.InvalidFieldProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.NotEnoughStockProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.PurchaseLimitExceededProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.RequestInProgressProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.SalesClosedProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.SeatsUnavailableProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.ShowNotOnSaleProblem;
import com.butaca.core.booking.infrastructure.http.HoldDetails.HeldSeat;
import com.butaca.core.booking.infrastructure.http.HoldDetails.HoldStatus;
import com.butaca.core.booking.infrastructure.http.OrderDetails.OrderFailureReason;
import com.butaca.core.booking.infrastructure.http.OrderDetails.OrderStatus;
import com.butaca.core.booking.infrastructure.http.ShowAvailability.SectionAvailability;
import com.butaca.core.booking.infrastructure.http.StartOrderRequest.AttendeeRequest;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The snapshot comes from the types. This checks that Jackson writes them the same way. */
@JsonTest
class BookingJsonTest {

    private static final UUID ID = new UUID(0, 1);
    private static final Instant DATE = Instant.parse("2027-03-20T21:00:00Z");
    private static final Money PRICE = new Money(4500, Currency.getInstance("EUR"));

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();

    @Autowired
    private JsonMapper json;

    @Test
    void writesWhatIsLeftAsTheSnapshotSays() {
        var sections =
                List.of(new SectionAvailability(ID, 3, List.of(ID)), new SectionAvailability(ID, 500, List.of()));

        snapshot.assertDescribes("ShowAvailability", json.valueToTree(new ShowAvailability(ID, sections)));
        snapshot.assertDescribes("AllowanceDetails", json.valueToTree(new AllowanceDetails(4, 1)));
    }

    @Test
    void writesAHoldAsTheSnapshotSays() {
        var seat = new HeldSeat(ID, "A", 1);

        for (var seats : List.of(List.of(seat), List.<HeldSeat>of())) {
            var hold = new HoldDetails(ID, ID, ID, seats, 1, PRICE, PRICE, HoldStatus.ACTIVE, DATE, DATE);
            snapshot.assertDescribes("HoldDetails", json.valueToTree(hold));
        }
    }

    @Test
    void writesOrdersAsTheSnapshotSays() {
        var completed = order(OrderStatus.COMPLETED, null);
        var cancelled = order(OrderStatus.CANCELLED, OrderFailureReason.PAYMENT_DECLINED);

        JsonNode middle = json.valueToTree(new OrderPage(List.of(completed, cancelled), "next"));
        JsonNode last = json.valueToTree(new OrderPage(List.of(), null));

        snapshot.assertDescribes("OrderPage", middle);
        snapshot.assertDescribes("OrderPage", last);
        assertThat(middle.at("/items/0").has("failureReason")).isFalse();
        assertThat(middle.at("/items/1/failureReason").asString()).isEqualTo("PAYMENT_DECLINED");
        assertThat(last.has("nextCursor")).isFalse();
    }

    static Stream<Arguments> states() {
        return Stream.of(
                arguments("AUTHORIZING", new Authorizing()),
                arguments("CAPTURING", new Capturing()),
                arguments("ISSUING", new Issuing()),
                arguments("COMPLETED", new Completed()),
                arguments("VOIDING DEADLINE_PASSED", new Voiding(DEADLINE_PASSED)),
                arguments("CANCELLED PAYMENT_DECLINED", new Cancelled(PAYMENT_DECLINED)),
                arguments("CANCELLED PAYMENT_UNAVAILABLE", new Cancelled(PAYMENT_UNAVAILABLE)),
                arguments("CANCELLED CAPTURE_FAILED", new Cancelled(CAPTURE_FAILED)),
                arguments("REFUNDING TICKETS_NOT_ISSUED", new Refunding(TICKETS_NOT_ISSUED)),
                arguments("REFUNDED TICKETS_NOT_ISSUED", new Refunded(TICKETS_NOT_ISSUED)));
    }

    @ParameterizedTest
    @MethodSource("states")
    void writesEveryStateAsTheSnapshotSays(String expected, OrderState state) {
        JsonNode written = json.valueToTree(OrderDetails.of(new OrderReading(
                new OrderId(ID), new ShowId(ID), "Example Show", DATE, "Stalls", 1, PRICE, state, DATE)));

        snapshot.assertDescribes("OrderDetails", written);
        String reason = written.has("failureReason")
                ? " " + written.path("failureReason").asString()
                : "";
        assertThat(written.path("status").asString() + reason).isEqualTo(expected);
    }

    /** Modules cannot use the general validation problem, so this one must look the same. */
    @Test
    void writesAnInvalidFieldLikeAnyValidationProblem() {
        JsonNode written = json.valueToTree(new InvalidFieldProblem("quantity", "is wrong"));

        snapshot.assertDescribesProblem("ValidationProblem", written);
        assertThat(written.at("/errors/0/field").asString()).isEqualTo("quantity");
    }

    static Stream<Arguments> problems() {
        return Stream.of(
                arguments("409 /problems/not-enough-stock", new NotEnoughStockProblem()),
                arguments("409 /problems/seats-unavailable", new SeatsUnavailableProblem(List.of(ID))),
                arguments("409 /problems/show-not-on-sale", new ShowNotOnSaleProblem(DATE)),
                arguments("409 /problems/sales-closed", new SalesClosedProblem()),
                arguments("422 /problems/purchase-limit-exceeded", new PurchaseLimitExceededProblem(4, 1)),
                arguments("409 /problems/hold-expired", new HoldExpiredProblem()),
                arguments("409 /problems/hold-not-active", new HoldNotActiveProblem()),
                arguments("422 /problems/idempotency-key-reused", new IdempotencyKeyReusedProblem()),
                arguments("409 /problems/request-in-progress", new RequestInProgressProblem()));
    }

    @ParameterizedTest
    @MethodSource("problems")
    void writesEachProblemAsTheSnapshotSays(String statusAndType, Record problem) {
        JsonNode written = json.valueToTree(problem);

        snapshot.assertDescribesProblem(problem.getClass().getSimpleName(), written);
        assertThat(written.path("status").asString() + " "
                        + written.path("type").asString())
                .isEqualTo(statusAndType);
    }

    @Test
    void neverPutsNamesOrTokensInALog() {
        var attendee = new AttendeeRequest("Example Person");
        var order = new StartOrderRequest(ID, List.of(attendee), "example-token");

        assertThat(attendee.toString()).doesNotContain("Example Person");
        assertThat(order.toString()).contains(ID.toString()).doesNotContain("Example Person", "example-token");
    }

    private static OrderDetails order(OrderStatus status, @Nullable OrderFailureReason failureReason) {
        return new OrderDetails(ID, ID, "Example Show", DATE, "Stalls", 1, PRICE, status, failureReason, DATE);
    }
}
