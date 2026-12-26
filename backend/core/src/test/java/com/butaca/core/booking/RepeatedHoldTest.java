package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult.KeyReused;
import com.butaca.core.booking.application.PlaceHoldResult.NotEnoughStock;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.application.PlaceHoldResult.RequestInProgress;
import com.butaca.core.booking.application.ReleaseHold;
import com.butaca.core.booking.domain.RequestedPlaces.Seats;
import com.butaca.core.booking.domain.Seat;
import com.butaca.core.booking.domain.SeatHold;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SeatId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The idempotency of {@code POST /holds}. */
@BookingTest
class RepeatedHoldTest {

    @Autowired
    private PlaceHold placeHold;

    @Autowired
    private ReleaseHold releaseHold;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private OrderScenario orders;

    @RepeatedTest(10)
    void theSameRequestInParallelCreatesOneHold() throws Exception {
        var show = scenario.create(aShow().generalAdmission(100));
        var section = show.sections().getFirst().id();
        var request = request(show, 3);

        var results = Race.run(8, () -> placeHold.place(request));

        assertThat(scenario.holdsWithStatus(section, "ACTIVE")).isOne();
        assertThat(scenario.held(section)).isEqualTo(3);
        assertThat(scenario.tickets(request.buyer(), show.id())).isEqualTo(3);
        assertThat(results)
                .hasAtLeastOneElementOfType(Placed.class)
                .allSatisfy(result -> assertThat(result).isInstanceOfAny(Placed.class, RequestInProgress.class));
        assertThat(results.stream()
                        .filter(Placed.class::isInstance)
                        .map(placed -> ((Placed) placed).reading().hold().id())
                        .distinct())
                .hasSize(1);
        orders.assertEverythingAddsUp(show);
    }

    @Test
    void theKeyBelongsToOneBuyer() {
        var show = scenario.create(aShow().generalAdmission(10));
        var first = request(show, 1);
        var second = new PlaceHold.Request(
                new BuyerId(UUID.randomUUID()), first.idempotencyKey(), first.show(), first.section(), first.places());

        assertThat(scenario.hold(first)).isNotEqualTo(scenario.hold(second));
    }

    @Test
    void aRejectionIsNotRemembered() {
        var show = scenario.create(aShow().generalAdmission(5));
        var section = show.sections().getFirst().id();
        var earlier = request(show, 4);
        var hold = scenario.hold(earlier);
        var request = request(show, 2);

        assertThat(placeHold.place(request)).isInstanceOf(NotEnoughStock.class);
        assertThat(scenario.placesOfActiveHolds(section)).isEqualTo(4);

        releaseHold.release(hold, earlier.buyer());
        assertThat(placeHold.place(request)).isInstanceOf(Placed.class);
        assertThat(scenario.held(section)).isEqualTo(2);
    }

    @Test
    void theOrderOfTheSeatsDoesNotMatter() {
        var show = scenario.create(aShow().numbered(10));
        var section = show.sections().getFirst();
        var seats = seatsOf(section);
        var first = requestSeats(show, seats.subList(0, 3));
        var hold = scenario.hold(first);

        assertThat(scenario.hold(sameKey(first, List.of(seats.get(2), seats.get(0), seats.get(1)))))
                .isEqualTo(hold);
        assertThat(placeHold.place(sameKey(first, seats.subList(0, 2)))).isInstanceOf(KeyReused.class);
        assertThat(placeHold.place(sameKey(first, seats.subList(1, 4)))).isInstanceOf(KeyReused.class);
        assertThat(scenario.takenSeats(section.id())).hasSize(3);

        releaseHold.release(hold, first.buyer());

        assertThat(scenario.hold(sameKey(first, seats.subList(0, 3).reversed())))
                .isEqualTo(hold);
        assertThat(placeHold.place(sameKey(first, seats.subList(1, 4)))).isInstanceOf(KeyReused.class);
        assertThat(scenario.takenSeats(section.id())).isEmpty();
    }

    @RepeatedTest(10)
    void theSameSeatsInParallelCreateOneHold() throws Exception {
        var show = scenario.create(aShow().numbered(10));
        var section = show.sections().getFirst();
        var request = requestSeats(show, seatsOf(section).subList(0, 3));

        var results = Race.run(8, () -> placeHold.place(request));

        assertThat(results)
                .hasAtLeastOneElementOfType(Placed.class)
                .allSatisfy(result -> assertThat(result).isInstanceOfAny(Placed.class, RequestInProgress.class));
        var holds = results.stream()
                .filter(Placed.class::isInstance)
                .map(placed -> ((Placed) placed).reading().hold())
                .toList();
        assertThat(holds.stream().map(SeatHold::id).distinct()).hasSize(1);
        assertThat(holds)
                .allSatisfy(hold -> assertThat(hold.seats())
                        .extracting(Seat::id)
                        .containsExactlyElementsOf(seatsOf(section).subList(0, 3)));
        assertThat(scenario.holdsWithStatus(section.id(), "ACTIVE")).isOne();
        assertThat(scenario.takenSeats(section.id())).hasSize(3);
        assertThat(scenario.tickets(request.buyer(), show.id())).isEqualTo(3);
        orders.assertEverythingAddsUp(show);
    }

    private static PlaceHold.Request sameKey(PlaceHold.Request first, List<SeatId> seats) {
        return new PlaceHold.Request(
                first.buyer(), first.idempotencyKey(), first.show(), first.section(), new Seats(Set.copyOf(seats)));
    }
}
