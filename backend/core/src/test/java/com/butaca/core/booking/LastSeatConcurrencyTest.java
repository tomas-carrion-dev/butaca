package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.application.PlaceHoldResult.SeatsUnavailable;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

/** Invariant 1: many buyers, one seat, one winner. */
@BookingTest
class LastSeatConcurrencyTest {

    private static final int BUYERS = 16;

    @Autowired
    private PlaceHold placeHold;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private OrderScenario orders;

    @RepeatedTest(20)
    void oneBuyerGetsTheSeat() throws Exception {
        var show = scenario.create(aShow().numbered(1));
        var section = show.sections().getFirst();
        var seat = seatsOf(section);

        var results = Race.run(BUYERS, () -> placeHold.place(requestSeats(show, seat)));

        var winners = results.stream().filter(Placed.class::isInstance).toList();
        assertThat(winners).hasSize(1);
        assertThat(results)
                .filteredOn(result -> !(result instanceof Placed))
                .hasSize(BUYERS - 1)
                .containsOnly(new SeatsUnavailable(seat));
        var winner = ((Placed) winners.getFirst()).reading().hold().id();
        assertThat(scenario.takenSeats(section.id()))
                .containsExactly(new BookingScenario.TakenSeat(seat.getFirst().value(), winner.value()))
                .isEqualTo(scenario.seatsOfActiveHolds(section.id()));
        orders.assertEverythingAddsUp(show);
    }
}
