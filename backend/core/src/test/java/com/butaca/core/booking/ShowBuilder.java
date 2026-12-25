package com.butaca.core.booking;

import com.butaca.core.booking.application.Inventory.NewGeneralAdmissionSection;
import com.butaca.core.booking.application.Inventory.NewNumberedSection;
import com.butaca.core.booking.application.Inventory.NewSection;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.core.booking.domain.Seat;
import com.butaca.shared.Money;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/** A show on sale, unless the test says something else. */
public final class ShowBuilder {

    public static final Money PRICE = new Money(4500, Currency.getInstance("EUR"));

    private static final int SEATS_PER_ROW = 20;

    private final List<NewSection> sections = new ArrayList<>();
    private int maxTicketsPerBuyer = 100;
    private Instant salesOpenAt = Instant.now().minus(Duration.ofDays(1));
    private Instant startsAt = Instant.now().plus(Duration.ofDays(1));

    public static ShowBuilder aShow() {
        return new ShowBuilder();
    }

    public ShowBuilder salesOpenAt(Instant time) {
        salesOpenAt = time;
        return this;
    }

    public ShowBuilder startsAt(Instant time) {
        startsAt = time;
        return this;
    }

    public ShowBuilder maxTicketsPerBuyer(int limit) {
        maxTicketsPerBuyer = limit;
        return this;
    }

    public ShowBuilder generalAdmission(int capacity) {
        sections.add(new NewGeneralAdmissionSection(new SectionId(UUID.randomUUID()), "Floor", PRICE, capacity));
        return this;
    }

    public ShowBuilder numbered(int seats) {
        var places = IntStream.range(0, seats)
                .mapToObj(seat ->
                        new Seat(new SeatId(UUID.randomUUID()), "R" + seat / SEATS_PER_ROW, seat % SEATS_PER_ROW + 1))
                .toList();
        sections.add(new NewNumberedSection(new SectionId(UUID.randomUUID()), "Stalls", PRICE, places));
        return this;
    }

    ShowInventory build() {
        return new ShowInventory(
                new ShowId(UUID.randomUUID()),
                "Example Show",
                "Example Venue",
                startsAt,
                new SalesPolicy(1, salesOpenAt, maxTicketsPerBuyer),
                sections);
    }
}
