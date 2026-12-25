package com.butaca.core.booking.infrastructure;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.butaca.core.booking.BookingScenario;
import com.butaca.core.booking.BookingTest;
import com.butaca.core.booking.OrderScenario;
import com.butaca.core.booking.application.Orders;
import com.butaca.core.booking.domain.OrderFailureReason;
import com.butaca.core.booking.domain.OrderState;
import com.butaca.core.booking.domain.OrderState.Authorizing;
import com.butaca.core.booking.domain.OrderState.Cancelled;
import com.butaca.core.booking.domain.OrderState.Capturing;
import com.butaca.core.booking.domain.OrderState.Completed;
import com.butaca.core.booking.domain.OrderState.Issuing;
import com.butaca.core.booking.domain.OrderState.Refunded;
import com.butaca.core.booking.domain.OrderState.Refunding;
import com.butaca.core.booking.domain.OrderState.Voiding;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** What {@code booking.order_process} accepts and gives back. */
@BookingTest
class OrderTableTest {

    @Autowired
    private Orders orders;

    @Autowired
    private OrderScenario scenario;

    @Autowired
    private JdbcClient jdbc;

    private OrderId order;

    @BeforeEach
    void pay(@Autowired BookingScenario booking) {
        order = scenario.payFor(request(booking.create(aShow().generalAdmission(10)), 1));
    }

    static Stream<OrderState> states() {
        return Stream.of(
                new Authorizing(),
                new Capturing(),
                new Issuing(),
                new Completed(),
                new Voiding(OrderFailureReason.DEADLINE_PASSED),
                new Voiding(OrderFailureReason.CAPTURE_FAILED),
                new Cancelled(OrderFailureReason.PAYMENT_DECLINED),
                new Cancelled(OrderFailureReason.PAYMENT_UNAVAILABLE),
                new Cancelled(OrderFailureReason.DEADLINE_PASSED),
                new Cancelled(OrderFailureReason.CAPTURE_FAILED),
                new Refunding(OrderFailureReason.TICKETS_NOT_ISSUED),
                new Refunded(OrderFailureReason.TICKETS_NOT_ISSUED));
    }

    @ParameterizedTest
    @MethodSource("states")
    void givesBackTheStateThatItSaved(OrderState state) {
        var before = orders.findInProcess(order).orElseThrow();

        assertThat(orders.move(before, state)).isTrue();

        var after = orders.findInProcess(order).orElseThrow();
        assertThat(after.state()).isEqualTo(state);
        assertThat(after.version()).isEqualTo(before.version() + 1);
        assertThat(orders.move(before, new Capturing())).isFalse();
        assertThat(orders.findInProcess(order)).contains(after);
    }

    @ParameterizedTest
    @CsvSource({
        "AUTHORIZING, PAYMENT_DECLINED",
        "COMPLETED, TICKETS_NOT_ISSUED",
        "VOIDING,",
        "VOIDING, PAYMENT_DECLINED",
        "CANCELLED,",
        "CANCELLED, TICKETS_NOT_ISSUED",
        "REFUNDING,",
        "REFUNDED,",
        "REFUNDED, CAPTURE_FAILED",
        "PAID,",
    })
    void rejectsAStatusWithoutItsReason(String status, String reason) {
        var update = jdbc.sql("UPDATE booking.order_process SET status = ?, failure_reason = ? WHERE id = ?")
                .params(status, reason, order.value());

        assertThatThrownBy(update::update).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void savesWhenTheOrderStopsWaiting() {
        var saved = jdbc.sql("SELECT created_at, deadline_at FROM booking.order_process WHERE id = ?")
                .param(order.value())
                .query()
                .singleRow();

        assertThat(Duration.between(time(saved.get("created_at")), time(saved.get("deadline_at"))))
                .isEqualTo(Duration.ofMinutes(2));
    }

    private static OffsetDateTime time(Object column) {
        return ((java.sql.Timestamp) column).toInstant().atOffset(java.time.ZoneOffset.UTC);
    }
}
