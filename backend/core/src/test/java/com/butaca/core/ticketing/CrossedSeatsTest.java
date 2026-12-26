package com.butaca.core.ticketing;

import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.Race;
import com.butaca.core.ticketing.application.ConfirmedOrder;
import com.butaca.shared.SeatId;
import com.butaca.shared.ShowId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Orders that ask for some of the same seats, each in its own order. A deadlock makes a task fail. */
@TicketingTest
class CrossedSeatsTest {

    private static final int ROUNDS = 60;
    private static final int ORDERS = 6;
    private static final int SEATS = 12;
    private static final int SEATS_PER_ORDER = 8;

    @Autowired
    private TicketingScenario scenario;

    @Autowired
    private PublishedResults results;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void everyOrderGetsAllItsSeatsOrNone() throws Exception {
        long seed = new Random().nextLong();
        var random = new Random(seed);
        for (int round = 0; round < ROUNDS; round++) {
            var show = new ShowId(UUID.randomUUID());
            var seats = IntStream.range(0, SEATS)
                    .mapToObj(_ -> new SeatId(UUID.randomUUID()))
                    .toList();
            List<Callable<ConfirmedOrder>> tasks = Stream.generate(
                            () -> anOrder().show(show).seats(someOf(seats, random)))
                    .limit(ORDERS)
                    .<Callable<ConfirmedOrder>>map(order -> () -> scenario.issue(order))
                    .toList();

            var orders = Race.run(tasks);

            assertThat(orders).as("Seed " + seed).allSatisfy(this::hasAllOrNone);
            assertThat(orders)
                    .as("Seed " + seed)
                    .anySatisfy(order -> assertThat(results.issued(order.id())).hasSize(1));
            assertThat(seatsWithSeveralTickets(show)).as("Seed " + seed).isZero();
            scenario.assertTicketsAddUp(show);
        }
    }

    private void hasAllOrNone(ConfirmedOrder order) {
        boolean issued = !results.issued(order.id()).isEmpty();
        assertThat(results.issued(order.id())).hasSize(issued ? 1 : 0);
        assertThat(results.failed(order.id())).hasSize(issued ? 0 : 1);
        assertThat(scenario.ticketsOf(order.id())).hasSize(issued ? SEATS_PER_ORDER : 0);
    }

    private static List<SeatId> someOf(List<SeatId> seats, Random random) {
        var shuffled = new ArrayList<>(seats);
        Collections.shuffle(shuffled, random);
        return shuffled.subList(0, SEATS_PER_ORDER);
    }

    private int seatsWithSeveralTickets(ShowId show) {
        return jdbc.sql("""
                        SELECT count(*)
                        FROM (SELECT 1 FROM ticketing.ticket WHERE show_id = ? GROUP BY seat_id HAVING count(*) > 1) s
                        """).param(show.value()).query(Integer.class).single();
    }
}
