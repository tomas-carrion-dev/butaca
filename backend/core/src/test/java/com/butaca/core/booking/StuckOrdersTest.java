package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.ReportStuckOrders;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.shared.OrderId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;

/** A person is told about an order that does not move: once, and without personal data. */
@BookingTest
@ExtendWith(OutputCaptureExtension.class)
class StuckOrdersTest {

    @Autowired
    private ReportStuckOrders reportStuckOrders;

    @Autowired
    private BookingScenario booking;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private SentMessages sent;

    @Autowired
    private JdbcClient jdbc;

    private ShowInventory show;

    @BeforeEach
    void create() {
        show = booking.create(aShow().generalAdmission(100));
    }

    @ParameterizedTest
    @CsvSource({"CAPTURING,", "ISSUING,", "VOIDING, CAPTURE_FAILED", "REFUNDING, TICKETS_NOT_ISSUED"})
    void isReportedOnceAndStaysTheSame(String status, String reason, CapturedOutput output) {
        var order = pay();
        put(order, status, reason, "4 minutes 50 seconds");
        reportStuckOrders.report();
        assertThat(reportsOf(order, output)).isEmpty();
        String before = orders.statusOf(order);

        put(order, status, reason, "5 minutes");
        reportStuckOrders.report();
        reportStuckOrders.report();

        assertThat(reportsOf(order, output))
                .singleElement()
                .asString()
                .contains(
                        " ERROR ",
                        "has been " + status + " since",
                        show.id().value().toString(),
                        sent.of(order, AuthorizePayment.class)
                                .getFirst()
                                .headers()
                                .correlationId()
                                .toString())
                .doesNotContain("Attendee", OrderScenario.TOKEN);
        assertThat(orders.statusOf(order)).isEqualTo(before);
        assertThat(orders.versionOf(order)).isZero();
        assertThat(sent.of(order)).hasSize(1);
    }

    /** AUTHORIZING has its own deadline, and the rest are over. */
    @ParameterizedTest
    @CsvSource({"AUTHORIZING,", "COMPLETED,", "CANCELLED, PAYMENT_DECLINED", "REFUNDED, TICKETS_NOT_ISSUED"})
    void anOrderThatWaitsForNobodyIsNotReported(String status, String reason, CapturedOutput output) {
        var order = pay();
        put(order, status, reason, "1 day");

        reportStuckOrders.report();

        assertThat(reportsOf(order, output)).isEmpty();
    }

    /** More than two batches, and several instances that look at once. */
    @Test
    void severalInstancesReportEachOrderOnce(CapturedOutput output) throws Exception {
        List<OrderId> stuck = new ArrayList<>();
        for (int index = 0; index < 25; index++) {
            var order = pay();
            put(order, "CAPTURING", null, "1 hour");
            stuck.add(order);
        }

        Race.run(4, () -> {
            reportStuckOrders.report();
            return true;
        });
        // A run leaves out the orders that another one is taking
        reportStuckOrders.report();

        assertThat(stuck)
                .allSatisfy(order -> assertThat(reportsOf(order, output)).hasSize(1));
        orders.assertEverythingAddsUp(show);
    }

    @Test
    void theTimeStartsAgainWithEachStatus(CapturedOutput output) {
        var order = pay();
        put(order, "CAPTURING", null, "1 hour");
        reportStuckOrders.report();

        orders.answer(order, OrderMessage.PAYMENT_CAPTURE_FAILED);
        reportStuckOrders.report();
        assertThat(reportsOf(order, output)).hasSize(1);

        put(order, "VOIDING", "CAPTURE_FAILED", "1 hour");
        reportStuckOrders.report();
        assertThat(reportsOf(order, output)).hasSize(2).last().asString().contains("has been VOIDING");
    }

    private OrderId pay() {
        var order = orders.payFor(request(show, 1));
        orders.awaitDelivery(order);
        return order;
    }

    private void put(OrderId order, String status, String reason, String age) {
        jdbc.sql("""
                        UPDATE booking.order_process
                        SET status = ?, failure_reason = ?, status_since = now() - CAST(? AS INTERVAL)
                        WHERE id = ?
                        """).params(status, reason, age, order.value()).update();
    }

    private static List<String> reportsOf(OrderId order, CapturedOutput output) {
        return output.getAll()
                .lines()
                .filter(line ->
                        line.contains("has been") && line.contains(order.value().toString()))
                .toList();
    }
}
