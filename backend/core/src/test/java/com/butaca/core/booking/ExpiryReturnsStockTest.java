package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.ExpireHolds;
import com.butaca.core.booking.application.Inventory.NewSection;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.ReleaseHold;
import com.butaca.core.booking.application.ReleaseHold.Outcome;
import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.shared.BuyerId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.Stream;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Invariant 5: an expired hold returns its stock and its allowance, once. */
@BookingTest
class ExpiryReturnsStockTest {

    private static final int JOBS = 4;
    private static final int BUYERS = 4;
    private static final int SECTIONS = BUYERS;
    private static final int HOLDS_PER_BUYER = 15;
    private static final int PLACES_PER_HOLD = 2;
    private static final int STILL_HELD = 5;

    @Autowired
    private ExpireHolds expireHolds;

    @Autowired
    private ReleaseHold releaseHold;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void returnsOnlyThePlacesWhoseTimeIsOver() {
        var show = scenario.create(aShow().generalAdmission(20));
        var section = show.sections().getFirst().id();
        var buyer = new BuyerId(UUID.randomUUID());
        scenario.hold(request(buyer, show, STILL_HELD));
        scenario.endTimeOf(scenario.hold(request(buyer, show, 3)));
        scenario.endTimeOf(scenario.hold(request(buyer, show, 4)));
        assertThat(scenario.held(section)).isEqualTo(12);
        assertThat(scenario.tickets(buyer, show.id())).isEqualTo(12);

        expireHolds.expire();
        expireHolds.expire();

        assertThat(scenario.held(section)).isEqualTo(STILL_HELD).isEqualTo(scenario.placesOfActiveHolds(section));
        assertThat(scenario.tickets(buyer, show.id())).isEqualTo(STILL_HELD);
        assertThat(scenario.holdsWithStatus(section, "EXPIRED")).isEqualTo(2);
        orders.assertEverythingIsOver(show);
    }

    /**
     * Several buyers, shows and sections in each batch, while the same buyers place holds: without a
     * fixed order, the transactions would deadlock.
     */
    @RepeatedTest(5)
    void jobsInParallelReturnThePlacesOnce() throws Exception {
        var shows = List.of(showWithSections(), showWithSections());
        var buyers = Stream.generate(() -> new BuyerId(UUID.randomUUID()))
                .limit(BUYERS)
                .toList();
        shows.forEach(show -> addExpiredHolds(show, buyers));

        Race.run(rivals(shows, buyers));

        assertThat(shows).allSatisfy(show -> {
            assertThat(show.sections()).allSatisfy(section -> {
                int placed = section.equals(show.sections().getFirst()) ? BUYERS : 0;
                assertThat(scenario.held(section.id())).isEqualTo(STILL_HELD + placed);
                assertThat(scenario.holdsWithStatus(section.id(), "EXPIRED")).isEqualTo(BUYERS * HOLDS_PER_BUYER);
            });
            assertThat(buyers)
                    .allSatisfy(buyer ->
                            assertThat(scenario.tickets(buyer, show.id())).isEqualTo(STILL_HELD + 1));
            orders.assertEverythingIsOver(show);
        });
    }

    @RepeatedTest(20)
    void expiringAndReleasingAtOnceReturnsThePlacesOnce() throws Exception {
        var show = scenario.create(aShow().generalAdmission(20));
        var section = show.sections().getFirst().id();
        // Its places would hide nothing: returning the others twice leaves less than this
        var buyer = new BuyerId(UUID.randomUUID());
        scenario.hold(request(buyer, show, STILL_HELD));
        var contested = request(buyer, show, 2);
        var hold = scenario.hold(contested);
        scenario.endTimeOf(hold);

        List<Callable<Boolean>> rivals = List.of(
                () -> {
                    expireHolds.expire();
                    return true;
                },
                () -> releaseHold.release(hold, contested.buyer()) == Outcome.RELEASED,
                () -> releaseHold.release(hold, contested.buyer()) == Outcome.RELEASED);

        assertThat(Race.run(rivals)).containsOnly(true);
        assertThat(scenario.held(section)).isEqualTo(STILL_HELD);
        assertThat(scenario.placesOfActiveHolds(section)).isEqualTo(STILL_HELD);
        assertThat(scenario.tickets(buyer, show.id())).isEqualTo(STILL_HELD);
        orders.assertEverythingIsOver(show);
    }

    private ShowInventory showWithSections() {
        var show = aShow().maxTicketsPerBuyer(1_000);
        for (int section = 0; section < SECTIONS; section++) {
            show.generalAdmission(1_000);
        }
        return scenario.create(show);
    }

    /** Some jobs, and each buyer placing one more ticket in every show. */
    private List<Callable<Boolean>> rivals(List<ShowInventory> shows, List<BuyerId> buyers) {
        List<Callable<Boolean>> rivals = new ArrayList<>();
        for (int job = 0; job < JOBS; job++) {
            rivals.add(() -> {
                expireHolds.expire();
                return true;
            });
        }
        for (BuyerId buyer : buyers) {
            rivals.add(() -> {
                shows.forEach(show -> scenario.hold(request(buyer, show, 1)));
                return true;
            });
        }
        return rivals;
    }

    /** With random times, so every batch mixes the buyers and the sections in another order. */
    private void addExpiredHolds(ShowInventory show, List<BuyerId> buyers) {
        for (BuyerId buyer : buyers) {
            for (NewSection section : show.sections()) {
                jdbc.sql("""
                                INSERT INTO booking.seat_hold (buyer_id, idempotency_key, section_id, quantity,
                                                               unit_price_minor_units, currency, status, expires_at)
                                SELECT :buyer, gen_random_uuid(), :section, :quantity, 4500, 'EUR', 'ACTIVE',
                                       now() - random() * INTERVAL '1 hour'
                                FROM generate_series(1, :holds)
                                """)
                        .param("buyer", buyer.value())
                        .param("section", section.id().value())
                        .param("quantity", PLACES_PER_HOLD)
                        .param("holds", HOLDS_PER_BUYER)
                        .update();
            }
            jdbc.sql("INSERT INTO booking.buyer_allowance (buyer_id, show_id, tickets) VALUES (?, ?, ?)")
                    .params(buyer.value(), show.id().value(), SECTIONS * HOLDS_PER_BUYER * PLACES_PER_HOLD)
                    .update();
        }
        jdbc.sql("UPDATE booking.section SET held = ? WHERE show_id = ?")
                .params(BUYERS * HOLDS_PER_BUYER * PLACES_PER_HOLD, show.id().value())
                .update();
        // Still in time, so nobody returns their places: one in each section, and one of each buyer
        for (int index = 0; index < BUYERS; index++) {
            scenario.hold(new PlaceHold.Request(
                    buyers.get(index),
                    UUID.randomUUID(),
                    show.id(),
                    show.sections().get(index).id(),
                    new Quantity(STILL_HELD)));
        }
    }
}
