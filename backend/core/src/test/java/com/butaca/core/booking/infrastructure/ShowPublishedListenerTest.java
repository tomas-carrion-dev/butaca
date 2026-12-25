package com.butaca.core.booking.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.Seat;
import com.butaca.contracts.catalog.GeneralAdmissionSection;
import com.butaca.contracts.catalog.NumberedSection;
import com.butaca.contracts.catalog.SalesPolicy;
import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.core.booking.BookingTest;
import com.butaca.core.booking.Race;
import com.butaca.shared.Money;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

@BookingTest
class ShowPublishedListenerTest {

    private static final Instant SALES_OPEN_AT = Instant.parse("2027-01-10T10:00:00.123456Z");
    private static final Instant STARTS_AT = Instant.parse("2027-03-20T21:00:00Z");
    private static final Currency EUR = Currency.getInstance("EUR");

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    private final ShowId show = new ShowId(UUID.randomUUID());
    private final SectionId numbered = new SectionId(UUID.randomUUID());
    private final SectionId generalAdmission = new SectionId(UUID.randomUUID());

    private record SavedShow(Instant salesOpenAt, Instant startsAt) {}

    private record SavedSection(
            UUID id, boolean numbered, long priceMinorUnits, String currency, int capacity, int held, int sold) {}

    @Test
    void createsTheInventoryOfTheShow() {
        publish(message());

        awaitDelivery();
        assertInventory();
    }

    @Test
    void aRepeatedMessageCreatesOneInventory() throws Exception {
        var message = message();

        Race.run(6, () -> {
            publish(message);
            return true;
        });
        awaitDelivery();
        publish(message);

        awaitDelivery();
        assertInventory();
    }

    private void publish(ShowPublished message) {
        transaction.executeWithoutResult(status -> events.publishEvent(message));
    }

    /** A publication is deleted only when its listener succeeds. */
    private void awaitDelivery() {
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(jdbc.sql(
                                        "SELECT status FROM events.event_publication WHERE strpos(serialized_event, ?) > 0")
                                .param(show.value().toString())
                                .query(String.class)
                                .list())
                        .isEmpty());
    }

    private void assertInventory() {
        assertThat(jdbc.sql("SELECT sales_open_at, starts_at FROM booking.show WHERE id = ?")
                        .param(show.value())
                        .query(SavedShow.class)
                        .list())
                .containsExactly(new SavedShow(SALES_OPEN_AT, STARTS_AT));
        assertThat(jdbc.sql("""
                                SELECT id, numbered, price_minor_units, currency, capacity, held, sold
                                FROM booking.section WHERE show_id = ?
                                """).param(show.value()).query(SavedSection.class).list())
                .containsExactlyInAnyOrder(
                        new SavedSection(numbered.value(), true, 9000, "EUR", 2, 0, 0),
                        new SavedSection(generalAdmission.value(), false, 4500, "EUR", 500, 0, 0));
    }

    private ShowPublished message() {
        var seats = List.of(
                new Seat(new SeatId(UUID.randomUUID()), "A", 1), new Seat(new SeatId(UUID.randomUUID()), "A", 2));
        return new ShowPublished(
                new MessageHeaders(UUID.randomUUID(), Instant.parse("2026-12-24T18:30:00Z"), UUID.randomUUID()),
                show,
                "Example Show",
                "Example Venue",
                STARTS_AT,
                new SalesPolicy(1, SALES_OPEN_AT, 4),
                List.of(new NumberedSection(numbered, "Stalls", new Money(9000, EUR), seats)),
                List.of(new GeneralAdmissionSection(generalAdmission, "Floor", new Money(4500, EUR), 500)));
    }
}
