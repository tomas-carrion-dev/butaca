package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.BuyerAllowances.Allowance;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult.NotEnoughStock;
import com.butaca.core.booking.application.PlaceHoldResult.PurchaseLimitExceeded;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SectionId;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** What counts for the limit of a buyer, and what does not. */
@BookingTest
class PurchaseLimitTest {

    private final BuyerId buyer = new BuyerId(UUID.randomUUID());

    @Autowired
    private PlaceHold placeHold;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void theFirstRequestOfABuyerCannotExceedTheLimit() {
        var show = scenario.create(aShow().generalAdmission(100).maxTicketsPerBuyer(4));

        assertThat(placeHold.place(request(buyer, show, 5))).isEqualTo(new PurchaseLimitExceeded(new Allowance(4, 4)));

        assertThat(scenario.tickets(buyer, show.id())).isZero();
        assertThat(scenario.held(show.sections().getFirst().id())).isZero();
        assertThat(scenario.hold(request(buyer, show, 4))).isNotNull();
    }

    @Test
    void buyersAndShowsHaveSeparateAllowances() {
        var show = scenario.create(aShow().generalAdmission(100).maxTicketsPerBuyer(4));
        var otherShow = scenario.create(aShow().generalAdmission(100).maxTicketsPerBuyer(4));
        var otherBuyer = new BuyerId(UUID.randomUUID());

        scenario.hold(request(buyer, show, 4));
        scenario.hold(request(otherBuyer, show, 3));
        scenario.hold(request(buyer, otherShow, 2));

        assertThat(scenario.tickets(buyer, show.id())).isEqualTo(4);
        assertThat(scenario.tickets(otherBuyer, show.id())).isEqualTo(3);
        assertThat(scenario.tickets(buyer, otherShow.id())).isEqualTo(2);
    }

    @Test
    void aRequestWithoutEnoughStockDoesNotCount() {
        var show = scenario.create(aShow().generalAdmission(2));
        scenario.hold(request(buyer, show, 1));

        assertThat(placeHold.place(request(buyer, show, 2))).isInstanceOf(NotEnoughStock.class);

        assertThat(scenario.tickets(buyer, show.id())).isOne();
    }

    /** The row of the section is locked for longer than lock_timeout, after the allowance was taken. */
    @Test
    void aRequestThatFailsLaterDoesNotCount() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var section = show.sections().getFirst().id();

        try (var otherConnection = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(open -> {
                lock(section);
                Future<?> request = otherConnection.submit(() -> placeHold.place(request(buyer, show, 2)));
                assertThat(request)
                        .failsWithin(20, TimeUnit.SECONDS)
                        .withThrowableThat()
                        .withCauseInstanceOf(DataAccessException.class);
            });
        }

        assertThat(scenario.tickets(buyer, show.id())).isZero();
        assertThat(scenario.placesOfActiveHolds(section)).isZero();
    }

    /** The lock that a hold takes when it updates the counter. A stronger one would stop the insert before. */
    private void lock(SectionId section) {
        jdbc.sql("SELECT id FROM booking.section WHERE id = ? FOR NO KEY UPDATE")
                .param(section.value())
                .query(UUID.class)
                .single();
    }
}
