package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.core.invariants.CheckedShow;
import com.butaca.core.ticketing.TicketingScenario;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Invariant 3: a paid order that cannot have its tickets is refunded, and its places are sold again. */
@BookingTest
@ExtendWith(OutputCaptureExtension.class)
class IssueImpossibleTest {

    @Autowired
    private BookingScenario booking;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private TicketingScenario ticketing;

    @Autowired
    private SentMessages sent;

    @Test
    void refundsTheOrderAndReturnsThePlacesOnce(CapturedOutput output) {
        var show = booking.create(aShow().numbered(5));
        var section = show.sections().getFirst();
        var seats = seatsOf(section).subList(0, 2);
        // It should never happen: the seat already has a ticket of another order
        var invented = ticketing.issue(anOrder().show(show.id()).seats(seats.subList(1, 2)));
        var payment = orders.holdToPay(requestSeats(show, seats));
        var order = orders.pay(payment).id();

        orders.answer(order, OrderMessage.PAYMENT_AUTHORIZED, OrderMessage.PAYMENT_CAPTURED);

        assertThat(orders.statusOf(order)).isEqualTo("REFUNDING TICKETS_NOT_ISSUED");
        assertThat(orders.statusOf(payment.hold())).isEqualTo("SOLD");
        assertThat(booking.takenSeats(section.id())).hasSize(2);
        assertThat(alertsOf(output, order.value().toString()))
                .singleElement()
                .asString()
                .contains(
                        "ERROR",
                        show.id().value().toString(),
                        sent.of(order, AuthorizePayment.class)
                                .getFirst()
                                .headers()
                                .correlationId()
                                .toString())
                .doesNotContain("Attendee");

        orders.answer(order, OrderMessage.PAYMENT_REFUNDED, OrderMessage.PAYMENT_REFUNDED);

        assertThat(orders.statusOf(order)).isEqualTo("REFUNDED TICKETS_NOT_ISSUED");
        assertThat(orders.statusOf(payment.hold())).isEqualTo("RELEASED");
        assertThat(booking.takenSeats(section.id())).isEmpty();
        assertThat(booking.tickets(payment.buyer(), show.id())).isZero();
        assertThat(ticketing.ticketsOf(order)).isEmpty();
        assertThat(sent.of(order))
                .hasOnlyElementsOfTypes(
                        AuthorizePayment.class, CapturePayment.class, OrderConfirmed.class, RefundPayment.class)
                .hasSize(4);
        assertThat(alertsOf(output, order.value().toString())).hasSize(1);
        orders.assertEverythingIsOver(CheckedShow.of(show).withInventedOrder(invented.id()));
    }

    private static Stream<String> alertsOf(CapturedOutput output, String order) {
        return output.getAll().lines().filter(line -> line.contains("cannot be issued") && line.contains(order));
    }
}
