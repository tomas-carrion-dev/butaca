package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.OrderScenario.TOKEN;
import static com.butaca.core.booking.ShowBuilder.PRICE;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.TICKETING;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.core.booking.application.FindAvailability;
import com.butaca.core.booking.application.FindHold;
import com.butaca.core.booking.application.Inventory.AvailablePlaces;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.StartOrder;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.core.booking.domain.Seat;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.shared.OrderId;
import com.butaca.shared.SeatId;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

/** Whole purchases, with the real Ticketing. */
@BookingTest
class PurchaseTest {

    private record IssuedTicket(String attendee, UUID seat) {}

    @Autowired
    private FindAvailability findAvailability;

    @Autowired
    private FindHold findHold;

    @Autowired
    private BookingScenario booking;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private SentMessages sent;

    @Autowired
    private ModuleDatabases databases;

    @Test
    void sellsPlacesInGeneralAdmission() {
        var show = booking.create(aShow().generalAdmission(10));
        var section = show.sections().getFirst().id();
        var payment = orders.holdToPay(request(show, 3));

        var order = complete(payment);

        assertThat(ticketsOf(order))
                .containsExactly(
                        new IssuedTicket("Attendee 1", null),
                        new IssuedTicket("Attendee 2", null),
                        new IssuedTicket("Attendee 3", null));
        assertThat(booking.held(section)).isZero();
        assertThat(orders.sold(section)).isEqualTo(3);
        assertThat(available(show)).isEqualTo(new AvailablePlaces(section, 7, List.of()));
        assertThat(booking.tickets(payment.buyer(), show.id())).isEqualTo(3);
        orders.assertEverythingAddsUp(show);
    }

    /** The seats are chosen in another order than the one that the buyer sees, across two rows. */
    @Test
    void sellsNumberedSeatsToTheirAttendees() {
        var show = booking.create(aShow().numbered(30));
        var section = show.sections().getFirst();
        var chosen = IntStream.of(25, 3, 21, 10).mapToObj(seatsOf(section)::get).toList();
        var payment = orders.holdToPay(requestSeats(show, chosen));
        var seen = findHold.find(payment.hold(), payment.buyer()).orElseThrow().hold().seats().stream()
                .map(Seat::id)
                .map(SeatId::value)
                .toList();

        var order = complete(payment);

        assertThat(ticketsOf(order))
                .containsExactly(
                        new IssuedTicket("Attendee 1", seen.get(0)),
                        new IssuedTicket("Attendee 2", seen.get(1)),
                        new IssuedTicket("Attendee 3", seen.get(2)),
                        new IssuedTicket("Attendee 4", seen.get(3)));
        assertThat(orders.sold(section.id())).isZero();
        assertThat(booking.held(section.id())).isZero();
        assertThat(available(show).available()).isEqualTo(26);
        assertThat(available(show).takenSeats()).containsExactlyInAnyOrderElementsOf(chosen);
        orders.assertEverythingAddsUp(show);
    }

    @Test
    void everyMessageCarriesWhatItsReaderNeeds() {
        var show = booking.create(aShow().generalAdmission(10));
        var payment = orders.holdToPay(request(show, 2));

        var order = complete(payment);

        var authorize = sent.of(order, AuthorizePayment.class).getFirst();
        assertThat(authorize.showId()).isEqualTo(show.id());
        assertThat(authorize.amount()).isEqualTo(PRICE.times(2));
        assertThat(authorize.paymentToken()).isEqualTo(TOKEN);
        var capture = sent.of(order, CapturePayment.class).getFirst();
        assertThat(capture.showId()).isEqualTo(show.id());
        var confirmed = sent.of(order, OrderConfirmed.class).getFirst();
        assertThat(confirmed.buyerId()).isEqualTo(payment.buyer());
        assertThat(confirmed.showId()).isEqualTo(show.id());
        assertThat(confirmed.showTitle()).isEqualTo("Example Show");
        assertThat(confirmed.venue()).isEqualTo("Example Venue");
        assertThat(confirmed.sectionName()).isEqualTo("Floor");
        assertThat(List.of(
                        capture.headers().correlationId(), confirmed.headers().correlationId()))
                .containsOnly(authorize.headers().correlationId());
        assertThat(List.of(
                        authorize.headers().messageId(),
                        capture.headers().messageId(),
                        confirmed.headers().messageId()))
                .doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @EnumSource(
            value = OrderMessage.class,
            names = {"PAYMENT_DECLINED", "PAYMENT_UNAVAILABLE"})
    void anOrderWithoutPaymentReturnsItsPlaces(OrderMessage answer) {
        var show = booking.create(aShow().generalAdmission(10).numbered(5));
        var general = orders.payFor(request(show, 3));
        var numbered = orders.payFor(
                requestSeats(show, seatsOf(show.sections().getLast()).subList(0, 2)));

        for (OrderId order : List.of(general, numbered)) {
            orders.answer(order, answer, answer);

            assertThat(orders.statusOf(order)).isEqualTo("CANCELLED " + answer);
            assertThat(orders.historyOf(order)).containsExactly(answer.name(), answer + " ignored");
            assertThat(sent.of(order)).singleElement().isInstanceOf(AuthorizePayment.class);
        }
        assertThat(findAvailability.find(show.id()))
                .extracting(AvailablePlaces::available)
                .containsExactlyInAnyOrder(10, 5);
        orders.assertEverythingAddsUp(show);
    }

    @Test
    void aFailedCaptureIsVoidedBeforeReturningThePlaces() {
        var show = booking.create(aShow().generalAdmission(10));
        var order = orders.payFor(request(show, 3));

        orders.answer(order, OrderMessage.PAYMENT_AUTHORIZED, OrderMessage.PAYMENT_CAPTURE_FAILED);

        assertThat(sent.of(order, VoidPayment.class))
                .singleElement()
                .satisfies(message -> assertThat(message.showId()).isEqualTo(show.id()));
        assertThat(available(show).available()).isEqualTo(7);

        orders.answer(order, OrderMessage.PAYMENT_VOIDED);

        assertThat(orders.statusOf(order)).isEqualTo("CANCELLED CAPTURE_FAILED");
        assertThat(available(show).available()).isEqualTo(10);
        orders.assertEverythingAddsUp(show);
    }

    /** From sold and not from held, which another buyer is using. */
    @Test
    void aRefundInGeneralAdmissionReturnsSoldPlaces() {
        var show = booking.create(aShow().generalAdmission(10));
        var section = show.sections().getFirst().id();
        var payment = orders.holdToPay(request(show, 3));
        booking.hold(request(show, 4));
        var order = orders.pay(payment).id();
        orders.answer(order, OrderMessage.PAYMENT_AUTHORIZED);
        // Ticketing would issue these tickets, so the order is taken to the refund by hand
        databases.of(BOOKING).sql("""
                        UPDATE booking.order_process SET status = 'REFUNDING', failure_reason = 'TICKETS_NOT_ISSUED'
                        WHERE id = ?
                        """).param(order.value()).update();
        databases
                .of(BOOKING)
                .sql("UPDATE booking.seat_hold SET status = 'SOLD' WHERE id = ?")
                .param(payment.hold().value())
                .update();
        databases
                .of(BOOKING)
                .sql("UPDATE booking.section SET held = held - 3, sold = 3 WHERE id = ?")
                .param(section.value())
                .update();

        orders.answer(order, OrderMessage.PAYMENT_REFUNDED);

        assertThat(orders.statusOf(order)).isEqualTo("REFUNDED TICKETS_NOT_ISSUED");
        assertThat(orders.sold(section)).isZero();
        assertThat(booking.held(section)).isEqualTo(4);
        assertThat(booking.tickets(payment.buyer(), show.id())).isZero();
        orders.assertEverythingAddsUp(show);
    }

    private OrderId complete(StartOrder.Request payment) {
        var order = orders.pay(payment).id();
        orders.answer(order, OrderMessage.PAYMENT_AUTHORIZED, OrderMessage.PAYMENT_CAPTURED);

        assertThat(orders.statusOf(order)).isEqualTo("COMPLETED");
        assertThat(orders.statusOf(payment.hold())).isEqualTo("SOLD");
        assertThat(orders.historyOf(order)).containsExactly("PAYMENT_AUTHORIZED", "PAYMENT_CAPTURED", "TICKETS_ISSUED");
        return order;
    }

    /** Of the first section. */
    private AvailablePlaces available(ShowInventory show) {
        return findAvailability.find(show.id()).getFirst();
    }

    private List<IssuedTicket> ticketsOf(OrderId order) {
        return databases
                .of(TICKETING)
                .sql("SELECT attendee_name AS attendee, seat_id AS seat FROM ticketing.ticket"
                        + " WHERE order_id = ? ORDER BY position")
                .param(order.value())
                .query(IssuedTicket.class)
                .list();
    }
}
