package com.butaca.core.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.core.booking.domain.RequestedPlaces.Seats;
import com.butaca.shared.Money;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SeatHoldTest {

    private static final ShowId SHOW = new ShowId(new UUID(0, 1));
    private static final SectionId SECTION = new SectionId(new UUID(0, 2));
    private static final Instant EXPIRY = Instant.parse("2027-03-01T10:10:00Z");

    @ParameterizedTest
    @CsvSource({
        "ACTIVE,   2027-03-01T10:09:59.999Z, ACTIVE",
        "ACTIVE,   2027-03-01T10:10:00Z,     EXPIRED",
        "RELEASED, 2027-03-01T10:09:59Z,     RELEASED",
        "RELEASED, 2027-03-01T10:10:00Z,     RELEASED",
        "EXPIRED,  2027-03-01T10:10:00Z,     EXPIRED",
    })
    void anActiveHoldExpiresAtItsTime(HoldStatus saved, Instant now, HoldStatus expected) {
        assertThat(hold(saved).statusAt(now)).isEqualTo(expected);
    }

    @Test
    void multipliesThePriceByTheQuantity() {
        assertThat(hold(HoldStatus.ACTIVE).totalPrice()).isEqualTo(new Money(13_500, Currency.getInstance("EUR")));
    }

    @Test
    void recognisesTheRequestThatCreatedIt() {
        var hold = hold(HoldStatus.ACTIVE);
        var seat = new SeatId(new UUID(0, 3));

        assertThat(hold.isFor(SHOW, SECTION, new Quantity(3))).isTrue();
        assertThat(hold.isFor(new ShowId(new UUID(0, 9)), SECTION, new Quantity(3)))
                .isFalse();
        assertThat(hold.isFor(SHOW, new SectionId(new UUID(0, 9)), new Quantity(3)))
                .isFalse();
        assertThat(hold.isFor(SHOW, SECTION, new Quantity(2))).isFalse();
        assertThat(hold.isFor(SHOW, SECTION, new Seats(Set.of(seat)))).isFalse();
    }

    @Test
    void aHoldNeedsPlaces() {
        assertThat(new Quantity(1).quantity()).isOne();
        assertThatThrownBy(() -> new Quantity(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Seats(Set.of())).isInstanceOf(IllegalArgumentException.class);
    }

    private static SeatHold hold(HoldStatus status) {
        return hold(status, 3);
    }

    private static SeatHold hold(HoldStatus status, int quantity) {
        var price = new Money(4500, Currency.getInstance("EUR"));
        return new SeatHold(new HoldId(new UUID(0, 4)), SHOW, SECTION, List.of(), quantity, price, status, EXPIRY);
    }

    @Test
    void recognisesTheSameSeatsInAnyOrder() {
        var first = seat(1, "A", 1);
        var second = seat(2, "A", 2);
        var hold = hold(HoldStatus.ACTIVE, 2).withSeats(List.of(first, second));

        assertThat(hold.isFor(SHOW, SECTION, new Seats(Set.of(second.id(), first.id()))))
                .isTrue();
        assertThat(hold.isFor(SHOW, SECTION, new Seats(Set.of(first.id())))).isFalse();
        assertThat(hold.isFor(SHOW, SECTION, new Seats(Set.of(first.id(), new SeatId(new UUID(0, 9))))))
                .isFalse();
        assertThat(hold.isFor(SHOW, SECTION, new Quantity(2))).isFalse();
    }

    @Test
    void sortsItsSeatsByRowAndNumber() {
        var hold = hold(HoldStatus.RELEASED).withSeats(List.of(seat(1, "B", 1), seat(2, "A", 10), seat(3, "A", 9)));

        assertThat(hold.seats()).containsExactly(seat(3, "A", 9), seat(2, "A", 10), seat(1, "B", 1));
    }

    @Test
    void hasOneSeatForEachPlace() {
        assertThatThrownBy(() -> hold(HoldStatus.ACTIVE, 3).withSeats(List.of(seat(1, "A", 1), seat(2, "A", 2))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void seatsAreNumberedFromOne() {
        assertThatThrownBy(() -> seat(1, "A", 0)).isInstanceOf(IllegalArgumentException.class);
    }

    private static Seat seat(int id, String row, int number) {
        return new Seat(new SeatId(new UUID(0, id)), row, number);
    }
}
