package com.butaca.core.ticketing.infrastructure;

import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static com.butaca.core.ticketing.OrderBuilder.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.core.booking.MessageFaults;
import com.butaca.core.booking.MessageFaults.Hold;
import com.butaca.core.booking.MessageFaults.Moment;
import com.butaca.core.booking.Race;
import com.butaca.core.programs.MessagesOnTheirWay;
import com.butaca.core.ticketing.OrderBuilder;
import com.butaca.core.ticketing.PublishedResults;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.core.ticketing.TicketingTest;
import com.butaca.core.ticketing.application.IssueTickets;
import com.butaca.shared.SeatId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

@TicketingTest
class OrderConfirmedListenerTest {

    private static final Duration LIMIT = Duration.ofSeconds(20);
    private static final int COPIES = 6;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private TicketingScenario scenario;

    @Autowired
    private PublishedResults results;

    @Autowired
    private IssueTickets issueTickets;

    @Autowired
    private MessagesOnTheirWay messages;

    @Autowired
    private MessageFaults faults;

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

    /** A test that fails must not leave its faults to the next one. */
    @AfterEach
    void forgetFaults() {
        faults.clear();
    }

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

    /**
     * Half of the copies are issued at once, as with two instances, and half arrive with an id of their own. Then the
     * same one is sent again. Not at once: Modulith takes equal messages that leave together for the same one.
     */
    @Test
    void aRepeatedMessageIssuesOnce() throws Exception {
        for (var order :
                List.of(anOrder().seats(List.of(first, second)), anOrder().withoutSeats(2))) {
            var confirmed = order.build();
            var message = message(confirmed);
            List<Callable<Boolean>> copies = new ArrayList<>();
            for (int copy = 0; copy < COPIES; copy++) {
                boolean direct = copy % 2 == 0;
                copies.add(() -> {
                    if (direct) {
                        issueTickets.issue(confirmed, UUID.randomUUID());
                    } else {
                        publish(message(confirmed));
                    }
                    return true;
                });
            }

            Race.run(copies);
            awaitDelivery(message);
            for (int delivery = 0; delivery < 2; delivery++) {
                publish(message);
                awaitDelivery(message);
            }

            assertThat(scenario.ticketsOf(message.orderId())).hasSize(2);
            assertThat(results.issued(message.orderId())).hasSize(1);
            assertThat(results.failed(message.orderId())).isEmpty();
            scenario.assertTicketsAddUp(message.showId());
        }
    }

    @Test
    void aMessageThatWasHandledButNotConfirmedArrivesAgainAndIssuesNothing() {
        faults.failNext(OrderConfirmed.class, Moment.AFTER);
        var once = faults.holdNext(OrderConfirmed.class);
        var message = message(anOrder().seats(List.of(first, second)).build());
        Hold again;
        try {
            publish(message);
            await().atMost(LIMIT).until(() -> once.size() == 1);
            // Before the first delivery goes on, so the second one cannot pass by
            again = faults.holdNext(OrderConfirmed.class);
        } finally {
            once.release();
        }
        try {
            await().atMost(LIMIT).until(() -> again.size() == 1);
            assertThat(scenario.ticketsOf(message.orderId()))
                    .as("Saved by the first delivery")
                    .hasSize(2);
            assertThat(messages.of(message.orderId())).isNotEmpty();
        } finally {
            again.release();
        }
        awaitDelivery(message);

        assertThat(scenario.ticketsOf(message.orderId())).hasSize(2);
        assertThat(results.issued(message.orderId())).hasSize(1);
        assertThat(results.failed(message.orderId())).isEmpty();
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

    /** Until Ticketing has handled it, and Booking its result. An empty registry only means that Kafka has it. */
    private void awaitDelivery(OrderConfirmed message) {
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(messages.of(message.orderId())).isEmpty());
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
