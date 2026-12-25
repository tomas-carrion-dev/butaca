package com.butaca.core.booking;

import com.butaca.core.booking.application.Inventory.NewSection;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.shared.Money;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

/** A show on sale, unless the test says something else. */
public final class ShowBuilder {

    public static final Money PRICE = new Money(4500, Currency.getInstance("EUR"));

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
        return section(false, capacity);
    }

    public ShowBuilder numbered(int seats) {
        return section(true, seats);
    }

    private ShowBuilder section(boolean numbered, int capacity) {
        sections.add(new NewSection(new SectionId(UUID.randomUUID()), numbered, PRICE, capacity));
        return this;
    }

    ShowInventory build() {
        return new ShowInventory(
                new ShowId(UUID.randomUUID()), startsAt, new SalesPolicy(1, salesOpenAt, maxTicketsPerBuyer), sections);
    }
}
