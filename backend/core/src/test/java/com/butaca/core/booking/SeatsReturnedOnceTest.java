package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.ExpireHolds;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.ReleaseHold;
import com.butaca.core.booking.application.ReleaseHold.Outcome;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.shared.BuyerId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.Stream;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

/** Invariant 5 with sections of both kinds in the same batches, and every way to end a hold at once. */
@BookingTest
class SeatsReturnedOnceTest {

    private static final int JOBS = 4;
    private static final int BUYERS = 4;
    private static final int HOLDS_PER_BUYER = 6;
    private static final int SEATS_PER_HOLD = 2;
    private static final int SEATS_PER_BUYER = (HOLDS_PER_BUYER + 1) * SEATS_PER_HOLD;

    @Autowired
    private ExpireHolds expireHolds;

    @Autowired
    private ReleaseHold releaseHold;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private OrderScenario orders;

    @RepeatedTest(10)
    void jobsAndBuyersReturnThePlacesOnce() throws Exception {
        long seed = new Random().nextLong();
        System.out.println("SeatsReturnedOnceTest seed: " + seed);
        var random = new Random(seed);
        var shows = List.of(newShow(), newShow());
        var buyers = Stream.generate(() -> new BuyerId(UUID.randomUUID()))
                .limit(BUYERS)
                .toList();
        List<Callable<Boolean>> rivals = new ArrayList<>();
        for (int index = 0; index < BUYERS; index++) {
            var buyer = buyers.get(index);
            var ended = endedHolds(shows, buyer, index, random);
            int stillFree = index * SEATS_PER_BUYER + HOLDS_PER_BUYER * SEATS_PER_HOLD;
            rivals.add(() -> ended.stream().allMatch(hold -> releaseHold.release(hold, buyer) == Outcome.RELEASED));
            rivals.add(() -> holdInEachShow(shows, buyer, stillFree));
        }
        for (int job = 0; job < JOBS; job++) {
            rivals.add(() -> {
                expireHolds.expire();
                return true;
            });
        }

        assertThat(Race.run(rivals)).containsOnly(true);

        assertThat(shows).allSatisfy(show -> {
            var numbered = show.sections().getLast().id();
            assertThat(scenario.takenSeats(numbered))
                    .hasSize(BUYERS * SEATS_PER_HOLD)
                    .containsExactlyInAnyOrderElementsOf(scenario.seatsOfActiveHolds(numbered));
            assertThat(scenario.held(numbered)).isZero();
            assertThat(scenario.held(show.sections().getFirst().id())).isEqualTo(BUYERS);
            assertThat(buyers)
                    .allSatisfy(buyer ->
                            assertThat(scenario.tickets(buyer, show.id())).isEqualTo(1 + SEATS_PER_HOLD));
            orders.assertEverythingIsOver(show);
        });
    }

    private ShowInventory newShow() {
        return scenario.create(aShow().generalAdmission(1_000).numbered(BUYERS * SEATS_PER_BUYER));
    }

    /** Holds of both kinds in every show, whose time is over, in random order. */
    private List<HoldId> endedHolds(List<ShowInventory> shows, BuyerId buyer, int index, Random random) {
        List<HoldId> holds = new ArrayList<>();
        for (ShowInventory show : shows) {
            for (int hold = 0; hold < HOLDS_PER_BUYER; hold++) {
                holds.add(scenario.hold(request(buyer, show, 1)));
                holds.add(holdSeats(show, buyer, index * SEATS_PER_BUYER + hold * SEATS_PER_HOLD));
            }
        }
        Collections.shuffle(holds, random);
        holds.forEach(scenario::endTimeOf);
        return holds;
    }

    private boolean holdInEachShow(List<ShowInventory> shows, BuyerId buyer, int firstSeat) {
        shows.forEach(show -> {
            scenario.hold(request(buyer, show, 1));
            holdSeats(show, buyer, firstSeat);
        });
        return true;
    }

    private HoldId holdSeats(ShowInventory show, BuyerId buyer, int firstSeat) {
        var seats = seatsOf(show.sections().getLast()).subList(firstSeat, firstSeat + SEATS_PER_HOLD);
        return scenario.hold(requestSeats(buyer, show, seats));
    }
}
