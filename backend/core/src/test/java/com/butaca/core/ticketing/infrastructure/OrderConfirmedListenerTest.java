package com.butaca.core.ticketing.infrastructure;

import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static com.butaca.core.ticketing.OrderBuilder.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.core.booking.Race;
import com.butaca.core.ticketing.OrderBuilder;
import com.butaca.core.ticketing.PublishedResults;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.core.ticketing.TicketingTest;
import com.butaca.shared.SeatId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

@TicketingTest
class OrderConfirmedListenerTest {

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private TicketingScenario scenario;

    @Autowired
    private PublishedResults results;

    @Autowired
    private JdbcClient jdbc;

    private final SeatId first = new SeatId(UUID.randomUUID());
    private final SeatId second = new SeatId(UUID.randomUUID());

    private record SavedTicket(
            int position,
            UUID buyerId,
            UUID showId,
            String showTitle,
            String venue,
            Instant showStartsAt,
            String sectionName,
            UUID seatId,
            String seatRow,
            Integer seatNumber,
            String attendeeName,
            int credentialVersion,
            String status) {}

    @Test
    void issuesATicketForEachSeat() {
        var order = anOrder().seats(List.of(first, second)).build();
        var message = message(order);

        publish(message);
        awaitDelivery(message);

        assertThat(savedTickets(message))
                .containsExactly(ticket(message, 1, first.value()), ticket(message, 2, second.value()));
        assertThat(results.failed(order.id())).isEmpty();
        assertThat(results.issued(order.id())).singleElement().satisfies(issued -> {
            assertThat(issued.headers().correlationId())
                    .isEqualTo(message.headers().correlationId());
            assertThat(issued.headers().messageId())
                    .isNotEqualTo(message.headers().messageId());
            assertThat(issued.headers().messageId().version()).isEqualTo(7);
        });
    }

    @Test
    void issuesTicketsWithoutSeats() {
        var message = message(anOrder().withoutSeats(3).build());

        publish(message);
        awaitDelivery(message);

        assertThat(savedTickets(message))
                .containsExactly(ticket(message, 1, null), ticket(message, 2, null), ticket(message, 3, null));
        assertThat(results.issued(message.orderId())).hasSize(1);
    }

    @Test
    void aRepeatedMessageIssuesOnce() throws Exception {
        for (var order :
                List.of(anOrder().seats(List.of(first, second)), anOrder().withoutSeats(2))) {
            var message = message(order.build());

            Race.run(6, () -> {
                publish(message);
                return true;
            });
            awaitDelivery(message);
            publish(message);
            awaitDelivery(message);

            assertThat(scenario.ticketsOf(message.orderId())).hasSize(2);
            assertThat(results.issued(message.orderId())).hasSize(1);
            assertThat(results.failed(message.orderId())).isEmpty();
            scenario.assertTicketsAddUp(message.showId());
        }
    }

    @Test
    void anOrderWithATakenSeatGetsNoTickets() {
        var show = new ShowId(UUID.randomUUID());
        var winner = scenario.issue(anOrder().show(show).seats(List.of(second)));
        var message = message(anOrder().show(show).seats(List.of(first, second)).build());

        publish(message);
        awaitDelivery(message);

        assertThat(scenario.ticketsOf(message.orderId())).isEmpty();
        assertThat(results.issued(message.orderId())).isEmpty();
        assertThat(results.failed(message.orderId()))
                .singleElement()
                .satisfies(failed -> assertThat(failed.headers().correlationId())
                        .isEqualTo(message.headers().correlationId()));
        assertThat(scenario.ticketsOf(winner.id())).hasSize(1);
    }

    /** The answer can be published again, but it never changes. */
    @Test
    void aRepeatedMessageOfAnOrderWithATakenSeatFailsAgain() {
        var show = new ShowId(UUID.randomUUID());
        scenario.issue(anOrder().show(show).seats(List.of(second)));
        var message = message(anOrder().show(show).seats(List.of(first, second)).build());

        for (int delivery = 0; delivery < 2; delivery++) {
            publish(message);
            awaitDelivery(message);
        }

        assertThat(scenario.ticketsOf(message.orderId())).isEmpty();
        assertThat(results.issued(message.orderId())).isEmpty();
        assertThat(results.failed(message.orderId())).isNotEmpty();
    }

    private void publish(OrderConfirmed message) {
        transaction.executeWithoutResult(_ -> events.publishEvent(message));
    }

    /** A publication is deleted only when its listener succeeds. */
    private void awaitDelivery(OrderConfirmed message) {
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(jdbc.sql(
                                        "SELECT status FROM events.event_publication WHERE strpos(serialized_event, ?) > 0")
                                .param(message.orderId().value().toString())
                                .query(String.class)
                                .list())
                        .isEmpty());
    }

    private List<SavedTicket> savedTickets(OrderConfirmed message) {
        return jdbc.sql("SELECT * FROM ticketing.ticket WHERE order_id = ? ORDER BY position")
                .param(message.orderId().value())
                .query(SavedTicket.class)
                .list();
    }

    private static SavedTicket ticket(OrderConfirmed message, int position, UUID seat) {
        return new SavedTicket(
                position,
                message.buyerId().value(),
                message.showId().value(),
                "Example Show",
                "Example Hall",
                OrderBuilder.STARTS_AT,
                "Stalls",
                seat,
                seat == null ? null : "A",
                seat == null ? null : position,
                OrderBuilder.ATTENDEE,
                1,
                "VALID");
    }
}
