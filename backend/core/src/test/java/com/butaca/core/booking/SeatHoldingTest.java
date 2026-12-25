package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.butaca.core.booking.application.ExpireHolds;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult.PurchaseLimitExceeded;
import com.butaca.core.booking.application.PlaceHoldResult.SeatsUnavailable;
import com.butaca.core.booking.application.PlaceHoldResult.UnknownSeats;
import com.butaca.core.booking.application.ReleaseHold;
import com.butaca.core.booking.domain.RequestedPlaces.Seats;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** The seats of a hold: all or none, and free again when it ends. */
@BookingTest
class SeatHoldingTest {

    private final BuyerId buyer = new BuyerId(UUID.randomUUID());

    @Autowired
    private PlaceHold placeHold;

    @Autowired
    private ReleaseHold releaseHold;

    @Autowired
    private ExpireHolds expireHolds;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    private ShowInventory show;
    private SectionId section;
    private List<SeatId> seats;

    @BeforeEach
    void createShow() {
        show = scenario.create(aShow().numbered(6).numbered(2).maxTicketsPerBuyer(4));
        section = show.sections().getFirst().id();
        seats = seatsOf(show.sections().getFirst());
    }

    @Test
    void theSeatsAreTheInventoryAndTheCounterStaysAtZero() {
        scenario.hold(requestSeats(buyer, show, seats.subList(0, 3)));

        assertThat(scenario.takenSeats(section))
                .hasSize(3)
                .containsExactlyInAnyOrderElementsOf(scenario.seatsOfActiveHolds(section));
        assertThat(scenario.held(section)).isZero();
        assertThat(scenario.tickets(buyer, show.id())).isEqualTo(3);
    }

    @Test
    void aTakenSeatRejectsTheWholeRequest() {
        scenario.hold(requestSeats(show, seats.subList(0, 2)));

        var result = placeHold.place(requestSeats(buyer, show, seats.subList(1, 4)));

        assertThat(result).isEqualTo(new SeatsUnavailable(List.of(seats.get(1))));
        assertNothingWasTakenByTheBuyer(2);
    }

    @Test
    void aSeatOutsideTheSectionRejectsTheWholeRequest() {
        scenario.hold(requestSeats(show, seats.subList(0, 2)));
        var foreign = seatsOf(show.sections().getLast()).getFirst();

        for (var outside : List.of(foreign, new SeatId(UUID.randomUUID()))) {
            // The first one is also taken: a seat that does not exist matters more
            var places = new Seats(Set.of(seats.get(0), seats.get(2), outside));
            var request = new PlaceHold.Request(buyer, UUID.randomUUID(), show.id(), section, places);

            assertThat(placeHold.place(request)).isEqualTo(new UnknownSeats());
        }
        assertNothingWasTakenByTheBuyer(2);
        assertThat(scenario.takenSeats(show.sections().getLast().id())).isEmpty();
    }

    @Test
    void theLimitCountsSeats() {
        assertThat(placeHold.place(requestSeats(buyer, show, seats.subList(0, 5))))
                .isInstanceOf(PurchaseLimitExceeded.class);
        assertNothingWasTakenByTheBuyer(0);
    }

    /** Someone else is changing the seat. Waiting for them could end in a deadlock. */
    @Test
    void aLockedSeatIsReportedAsTakenWithoutWaiting() throws Exception {
        try (var otherConnection = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(open -> {
                jdbc.sql("SELECT id FROM booking.seat WHERE id = ? FOR NO KEY UPDATE")
                        .param(seats.getFirst().value())
                        .query(UUID.class)
                        .single();

                var request =
                        otherConnection.submit(() -> placeHold.place(requestSeats(buyer, show, seats.subList(0, 2))));

                assertThat(request)
                        .succeedsWithin(20, TimeUnit.SECONDS)
                        .isEqualTo(new SeatsUnavailable(List.of(seats.getFirst())));
            });
        }
        assertNothingWasTakenByTheBuyer(0);
    }

    @Test
    void releasingFreesTheSeats() {
        var hold = scenario.hold(requestSeats(buyer, show, seats.subList(0, 3)));

        releaseHold.release(hold, buyer);

        assertNothingWasTakenByTheBuyer(0);
        assertThat(scenario.hold(requestSeats(show, seats.subList(0, 3)))).isNotNull();
    }

    @Test
    void expiringFreesTheSeats() {
        scenario.endTimeOf(scenario.hold(requestSeats(buyer, show, seats.subList(0, 3))));
        scenario.hold(requestSeats(show, seats.subList(3, 4)));

        expireHolds.expire();

        assertNothingWasTakenByTheBuyer(1);
        assertThat(scenario.hold(requestSeats(show, seats.subList(0, 3)))).isNotNull();
    }

    @Test
    void anEndedHoldNeverFreesTheSeatOfTheNextBuyer() {
        var ended = scenario.hold(requestSeats(buyer, show, seats.subList(0, 1)));
        releaseHold.release(ended, buyer);
        var next = scenario.hold(requestSeats(show, seats.subList(0, 1)));

        releaseHold.release(ended, buyer);
        expireHolds.expire();

        assertThat(scenario.takenSeats(section))
                .containsExactly(new BookingScenario.TakenSeat(seats.getFirst().value(), next.value()));
    }

    @Test
    void theDatabaseRejectsARepeatedSeatInTheInventory() {
        String insert = "INSERT INTO booking.seat (id, section_id, row_label, number) VALUES (?, ?, ?, ?)";

        assertThatThrownBy(() -> jdbc.sql(insert)
                        .params(UUID.randomUUID(), section.value(), "R0", 1)
                        .update())
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("seat_section_row_number_key");
        assertThatThrownBy(() -> jdbc.sql(insert)
                        .params(seats.getFirst().value(), section.value(), "Z", 1)
                        .update())
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("seat_pkey");
    }

    @Test
    void theDatabaseRejectsASeatWithoutAPositiveNumber() {
        assertThatThrownBy(() -> jdbc.sql(
                                "INSERT INTO booking.seat (id, section_id, row_label, number) VALUES (?, ?, 'Z', 0)")
                        .params(UUID.randomUUID(), section.value())
                        .update())
                .hasMessageContaining("seat_number_positive");
    }

    @Test
    void theDatabaseRejectsARepeatedSeatInAHold() {
        var hold = scenario.hold(requestSeats(buyer, show, seats.subList(0, 1)));

        assertThatThrownBy(() -> jdbc.sql("INSERT INTO booking.held_seat (hold_id, seat_id) VALUES (?, ?)")
                        .params(hold.value(), seats.getFirst().value())
                        .update())
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("held_seat_pkey");
    }

    private void assertNothingWasTakenByTheBuyer(int takenByOthers) {
        assertThat(scenario.takenSeats(section))
                .hasSize(takenByOthers)
                .containsExactlyInAnyOrderElementsOf(scenario.seatsOfActiveHolds(section));
        assertThat(scenario.tickets(buyer, show.id())).isZero();
        assertThat(scenario.ticketsOfActiveHolds(buyer, show.id())).isZero();
    }
}
