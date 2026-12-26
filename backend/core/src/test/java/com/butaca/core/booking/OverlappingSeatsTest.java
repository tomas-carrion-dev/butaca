package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.Inventory.NewSection;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.application.PlaceHoldResult.SeatsUnavailable;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.Seat;
import com.butaca.shared.SeatId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Invariant 1: crossed selections cause neither deadlocks nor partial holds. A round can end without
 * a winner, because each request can see as taken a seat that another one is about to give up.
 */
@BookingTest
class OverlappingSeatsTest {

    private static final int BUYERS = 12;
    private static final int REQUESTS_PER_BUYER = 5;
    private static final int SEATS = 40;
    private static final int LARGEST_REQUEST = 6;

    @Autowired
    private PlaceHold placeHold;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private OrderScenario orders;

    private record Answer(List<SeatId> requested, PlaceHoldResult result) {}

    @RepeatedTest(20)
    void crossedSelectionsAreHeldWholeOrNotAtAll() throws Exception {
        long seed = new Random().nextLong();
        System.out.println("OverlappingSeatsTest seed: " + seed);
        var show = scenario.create(aShow().numbered(SEATS));
        var section = show.sections().getFirst();

        var answers = Race.run(buyers(show, new Random(seed))).stream()
                .flatMap(List::stream)
                .toList();

        var taken = scenario.takenSeats(section.id());
        assertThat(answers).allSatisfy(answer -> assertAnswer(answer, taken));
        assertThat(taken)
                .containsExactlyInAnyOrderElementsOf(scenario.seatsOfActiveHolds(section.id()))
                .hasSize(seatsGiven(answers));
        assertTheRestIsFree(show, section);
        orders.assertEverythingAddsUp(show);
    }

    private List<Callable<List<Answer>>> buyers(ShowInventory show, Random random) {
        List<SeatId> seats = new ArrayList<>(seatsOf(show.sections().getFirst()));
        List<Callable<List<Answer>>> buyers = new ArrayList<>();
        for (int buyer = 0; buyer < BUYERS; buyer++) {
            List<List<SeatId>> selections = new ArrayList<>();
            for (int request = 0; request < REQUESTS_PER_BUYER; request++) {
                Collections.shuffle(seats, random);
                selections.add(List.copyOf(seats.subList(0, random.nextInt(LARGEST_REQUEST) + 1)));
            }
            buyers.add(() -> selections.stream()
                    .map(selection -> new Answer(selection, placeHold.place(requestSeats(show, selection))))
                    .toList());
        }
        return buyers;
    }

    private static void assertAnswer(Answer answer, List<BookingScenario.TakenSeat> taken) {
        assertThat(answer.result()).isInstanceOfAny(Placed.class, SeatsUnavailable.class);
        if (answer.result() instanceof SeatsUnavailable(var unavailable)) {
            assertThat(answer.requested()).containsAll(unavailable);
            assertThat(unavailable).isNotEmpty();
        } else if (answer.result() instanceof Placed(var reading)) {
            assertThat(reading.hold().seats())
                    .extracting(Seat::id)
                    .containsExactlyInAnyOrderElementsOf(answer.requested());
            assertThat(taken).containsAll(takenBy(reading.hold().id(), answer.requested()));
        }
    }

    private static List<BookingScenario.TakenSeat> takenBy(HoldId hold, List<SeatId> seats) {
        return seats.stream()
                .map(seat -> new BookingScenario.TakenSeat(seat.value(), hold.value()))
                .toList();
    }

    private static int seatsGiven(List<Answer> answers) {
        return answers.stream()
                .filter(answer -> answer.result() instanceof Placed)
                .mapToInt(answer -> answer.requested().size())
                .sum();
    }

    /** Nothing stays locked or taken by a rejected request. */
    private void assertTheRestIsFree(ShowInventory show, NewSection section) {
        var taken = scenario.takenSeats(section.id()).stream()
                .map(seat -> new SeatId(seat.seatId()))
                .toList();
        var free =
                seatsOf(section).stream().filter(seat -> !taken.contains(seat)).toList();

        free.forEach(seat -> scenario.hold(requestSeats(show, List.of(seat))));

        assertThat(scenario.takenSeats(section.id())).hasSize(SEATS);
    }
}
