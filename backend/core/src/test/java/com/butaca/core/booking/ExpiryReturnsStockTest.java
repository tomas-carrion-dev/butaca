package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.ExpireHolds;
import com.butaca.core.booking.application.Inventory.NewSection;
import com.butaca.core.booking.application.ReleaseHold;
import java.util.List;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Invariant 5: an expired hold returns its stock, once. */
@BookingTest
class ExpiryReturnsStockTest {

    private static final int SECTIONS = 8;
    private static final int HOLDS_PER_SECTION = 60;
    private static final int PLACES_PER_HOLD = 2;
    private static final int STILL_HELD = 5;

    @Autowired
    private ExpireHolds expireHolds;

    @Autowired
    private ReleaseHold releaseHold;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void returnsOnlyThePlacesWhoseTimeIsOver() {
        var show = scenario.create(aShow().generalAdmission(20));
        var section = show.sections().getFirst().id();
        scenario.hold(request(show, STILL_HELD));
        scenario.endTimeOf(scenario.hold(request(show, 3)));
        scenario.endTimeOf(scenario.hold(request(show, 4)));
        assertThat(scenario.held(section)).isEqualTo(12);

        expireHolds.expire();
        expireHolds.expire();

        assertThat(scenario.held(section)).isEqualTo(STILL_HELD).isEqualTo(scenario.placesOfActiveHolds(section));
        assertThat(scenario.holdsWithStatus(section, "EXPIRED")).isEqualTo(2);
    }

    /** Several sections in each batch: without a fixed order, the jobs would deadlock. */
    @RepeatedTest(5)
    void jobsInParallelReturnThePlacesOnce() throws Exception {
        var builder = aShow();
        for (int section = 0; section < SECTIONS; section++) {
            builder.generalAdmission(1_000);
        }
        var show = scenario.create(builder);
        show.sections().forEach(this::addExpiredHolds);

        Race.run(6, () -> {
            expireHolds.expire();
            return true;
        });

        assertThat(show.sections()).allSatisfy(section -> {
            assertThat(scenario.held(section.id())).isEqualTo(STILL_HELD);
            assertThat(scenario.holdsWithStatus(section.id(), "EXPIRED")).isEqualTo(HOLDS_PER_SECTION);
        });
    }

    @RepeatedTest(20)
    void expiringAndReleasingAtOnceReturnsThePlacesOnce() throws Exception {
        var show = scenario.create(aShow().generalAdmission(20));
        var section = show.sections().getFirst().id();
        // Its places would hide nothing: returning the others twice leaves less than this
        scenario.hold(request(show, STILL_HELD));
        var contested = request(show, 2);
        var hold = scenario.hold(contested);
        scenario.endTimeOf(hold);

        List<Callable<Boolean>> rivals = List.of(
                () -> {
                    expireHolds.expire();
                    return true;
                },
                () -> releaseHold.release(hold, contested.buyer()),
                () -> releaseHold.release(hold, contested.buyer()));

        assertThat(Race.run(rivals)).containsOnly(true);
        assertThat(scenario.held(section)).isEqualTo(STILL_HELD);
        assertThat(scenario.placesOfActiveHolds(section)).isEqualTo(STILL_HELD);
    }

    /** With random times, so every batch mixes the sections in another order. */
    private void addExpiredHolds(NewSection section) {
        jdbc.sql("""
                        INSERT INTO booking.seat_hold (buyer_id, idempotency_key, section_id, quantity,
                                                       unit_price_minor_units, currency, status, expires_at)
                        SELECT gen_random_uuid(), gen_random_uuid(), :section, :quantity, 4500, 'EUR', 'ACTIVE',
                               now() - random() * INTERVAL '1 hour'
                        FROM generate_series(1, :holds)
                        """)
                .param("section", section.id().value())
                .param("quantity", PLACES_PER_HOLD)
                .param("holds", HOLDS_PER_SECTION)
                .update();
        jdbc.sql("UPDATE booking.section SET held = :held WHERE id = :section")
                .param("held", HOLDS_PER_SECTION * PLACES_PER_HOLD + STILL_HELD)
                .param("section", section.id().value())
                .update();
    }
}
