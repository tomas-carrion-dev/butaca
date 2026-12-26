package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult;
import com.butaca.core.booking.application.PlaceHoldResult.NotEnoughStock;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.domain.OrderMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

/** Invariant 1: a general admission section never exceeds its capacity. */
@BookingTest
class SectionCapacityConcurrencyTest {

    private static final int BUYERS = 16;
    private static final int REQUESTS_PER_BUYER = 5;
    private static final int LARGEST_REQUEST = 6;
    private static final int CAPACITY = 100;
    private static final int SOLD = 7;

    @Autowired
    private PlaceHold placeHold;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private OrderScenario orders;

    private record Answer(int quantity, PlaceHoldResult result) {}

    @RepeatedTest(10)
    void randomQuantitiesNeverExceedTheCapacity() throws Exception {
        long seed = new Random().nextLong();
        System.out.println("SectionCapacityConcurrencyTest seed: " + seed);
        var show = scenario.create(aShow().generalAdmission(CAPACITY));
        var section = show.sections().getFirst().id();
        sell(show);

        var answers = Race.run(buyers(show, new Random(seed))).stream()
                .flatMap(List::stream)
                .toList();

        int held = scenario.held(section);
        int left = CAPACITY - SOLD - held;
        assertThat(left).isNotNegative();
        assertThat(held).isEqualTo(scenario.placesOfActiveHolds(section)).isEqualTo(placesGiven(answers));
        assertThat(answers)
                .filteredOn(answer -> !(answer.result() instanceof Placed))
                .isNotEmpty()
                .allSatisfy(rejected -> {
                    assertThat(rejected.result()).isInstanceOf(NotEnoughStock.class);
                    // Nobody returns places here, so what was left then is at least what is left now
                    assertThat(rejected.quantity()).isGreaterThan(left);
                });
        orders.assertEverythingAddsUp(show);
    }

    /** With a paid order, because the invariants compare what is sold with the holds. */
    private void sell(ShowInventory show) {
        var order = orders.payFor(request(show, SOLD));
        orders.answer(order, OrderMessage.PAYMENT_AUTHORIZED, OrderMessage.PAYMENT_CAPTURED);
        assertThat(orders.statusOf(order)).isEqualTo("COMPLETED");
    }

    private List<Callable<List<Answer>>> buyers(ShowInventory show, Random random) {
        List<Callable<List<Answer>>> buyers = new ArrayList<>();
        for (int buyer = 0; buyer < BUYERS; buyer++) {
            var quantities = random.ints(REQUESTS_PER_BUYER, 1, LARGEST_REQUEST + 1)
                    .boxed()
                    .toList();
            buyers.add(() -> quantities.stream()
                    .map(quantity -> new Answer(quantity, placeHold.place(request(show, quantity))))
                    .toList());
        }
        return buyers;
    }

    private static int placesGiven(List<Answer> answers) {
        return answers.stream()
                .filter(answer -> answer.result() instanceof Placed)
                .mapToInt(Answer::quantity)
                .sum();
    }
}
