package com.butaca.core.booking;

import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.application.PlaceHoldResult.PurchaseLimitExceeded;
import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.shared.BuyerId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

/** Invariant 8: a buyer with many sessions never has more tickets than the limit of the show. */
@BookingTest
class ParallelHoldsLimitTest {

    private static final int SESSIONS = 8;
    private static final int REQUESTS_PER_SESSION = 5;
    private static final int LARGEST_REQUEST = 4;
    private static final int LIMIT = 10;
    private static final int SECTIONS = 3;

    @Autowired
    private PlaceHold placeHold;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private OrderScenario orders;

    private record Answer(int quantity, PlaceHoldResult result) {}

    @RepeatedTest(10)
    void randomQuantitiesNeverExceedTheLimit() throws Exception {
        long seed = new Random().nextLong();
        System.out.println("ParallelHoldsLimitTest seed: " + seed);
        var builder = aShow().maxTicketsPerBuyer(LIMIT);
        for (int section = 0; section < SECTIONS; section++) {
            builder.generalAdmission(1_000);
        }
        var show = scenario.create(builder);
        var buyer = new BuyerId(UUID.randomUUID());

        var answers = Race.run(sessions(buyer, show, new Random(seed))).stream()
                .flatMap(List::stream)
                .toList();

        assertThat(scenario.tickets(buyer, show.id()))
                .isLessThanOrEqualTo(LIMIT)
                .isEqualTo(scenario.ticketsOfActiveHolds(buyer, show.id()))
                .isEqualTo(ticketsGiven(answers));
        assertThat(answers)
                .filteredOn(answer -> !(answer.result() instanceof Placed))
                .isNotEmpty()
                .allSatisfy(rejected -> {
                    assertThat(rejected.result()).isInstanceOf(PurchaseLimitExceeded.class);
                    var allowance = ((PurchaseLimitExceeded) rejected.result()).allowance();
                    assertThat(allowance.maxTicketsPerBuyer()).isEqualTo(LIMIT);
                    assertThat(rejected.quantity()).isGreaterThan(allowance.remaining());
                });
        orders.assertEverythingAddsUp(show);
    }

    private List<Callable<List<Answer>>> sessions(BuyerId buyer, ShowInventory show, Random random) {
        List<Callable<List<Answer>>> sessions = new ArrayList<>();
        for (int session = 0; session < SESSIONS; session++) {
            List<PlaceHold.Request> requests = random.ints(REQUESTS_PER_SESSION, 1, LARGEST_REQUEST + 1)
                    .mapToObj(quantity -> new PlaceHold.Request(
                            buyer,
                            UUID.randomUUID(),
                            show.id(),
                            show.sections().get(random.nextInt(SECTIONS)).id(),
                            new Quantity(quantity)))
                    .toList();
            sessions.add(() -> requests.stream()
                    .map(request -> new Answer(quantityOf(request), placeHold.place(request)))
                    .toList());
        }
        return sessions;
    }

    private static int quantityOf(PlaceHold.Request request) {
        return ((Quantity) request.places()).quantity();
    }

    private static int ticketsGiven(List<Answer> answers) {
        return answers.stream()
                .filter(answer -> answer.result() instanceof Placed)
                .mapToInt(Answer::quantity)
                .sum();
    }
}
