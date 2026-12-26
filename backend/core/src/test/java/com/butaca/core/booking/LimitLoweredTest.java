package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.BuyerAllowances.Allowance;
import com.butaca.core.booking.application.FindAllowance;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.application.PlaceHoldResult.PurchaseLimitExceeded;
import com.butaca.core.booking.application.ReleaseHold;
import com.butaca.core.invariants.CheckedShow;
import com.butaca.shared.BuyerId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Invariant 8 when the organizer changes the limit: it affects new holds only. */
@BookingTest
class LimitLoweredTest {

    private final BuyerId buyer = new BuyerId(UUID.randomUUID());

    @Autowired
    private PlaceHold placeHold;

    @Autowired
    private ReleaseHold releaseHold;

    @Autowired
    private FindAllowance findAllowance;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private OrderScenario orders;

    @Test
    void aLowerLimitKeepsTheHoldsAndRejectsNewOnes() {
        var show = scenario.create(aShow().generalAdmission(100).maxTicketsPerBuyer(6));
        scenario.hold(request(buyer, show, 2));
        scenario.hold(request(buyer, show, 3));

        scenario.changeLimit(show, 4);

        assertThat(scenario.ticketsOfActiveHolds(buyer, show.id())).isEqualTo(5);
        assertThat(findAllowance.find(buyer, show.id())).contains(new Allowance(4, 0));
        assertThat(placeHold.place(request(buyer, show, 1))).isEqualTo(new PurchaseLimitExceeded(new Allowance(4, 0)));
        assertThat(scenario.tickets(buyer, show.id())).isEqualTo(5);
        orders.assertEverythingAddsUp(show);
    }

    @Test
    void theBuyerCanHoldAgainAfterGoingBelowTheNewLimit() {
        var show = scenario.create(aShow().generalAdmission(100).maxTicketsPerBuyer(6));
        scenario.hold(request(buyer, show, 2));
        var released = scenario.hold(request(buyer, show, 3));
        scenario.changeLimit(show, 4);

        releaseHold.release(released, buyer);

        assertThat(findAllowance.find(buyer, show.id())).contains(new Allowance(4, 2));
        assertThat(placeHold.place(request(buyer, show, 3))).isEqualTo(new PurchaseLimitExceeded(new Allowance(4, 2)));
        assertThat(placeHold.place(request(buyer, show, 2))).isInstanceOf(Placed.class);
        orders.assertEverythingAddsUp(show);
    }

    @Test
    void aHigherLimitAppliesAtOnce() {
        var show = scenario.create(aShow().generalAdmission(100).maxTicketsPerBuyer(2));
        scenario.hold(request(buyer, show, 2));
        assertThat(placeHold.place(request(buyer, show, 1))).isInstanceOf(PurchaseLimitExceeded.class);

        scenario.changeLimit(show, 3);

        assertThat(placeHold.place(request(buyer, show, 1))).isInstanceOf(Placed.class);
        assertThat(findAllowance.find(buyer, show.id())).contains(new Allowance(3, 0));
        orders.assertEverythingAddsUp(new CheckedShow(show.id(), 3));
    }
}
