package com.butaca.core.booking.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.Seat;
import com.butaca.contracts.catalog.GeneralAdmissionSection;
import com.butaca.contracts.catalog.NumberedSection;
import com.butaca.contracts.catalog.SalesPolicy;
import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.core.booking.BookingTest;
import com.butaca.core.booking.Race;
import com.butaca.shared.Money;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** What Booking keeps from the messages of Catalog, in any order and repeated. */
@BookingTest
class CatalogMessagesTest {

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
    private final SeatId firstSeat = new SeatId(UUID.randomUUID());
    private final SeatId secondSeat = new SeatId(UUID.randomUUID());

    private record SavedShow(String title, String venue, Instant startsAt) {}

    private record SavedSeat(UUID id, UUID sectionId, String rowLabel, int number) {}

    private record SavedPolicy(long version, Instant salesOpenAt, int maxTicketsPerBuyer) {}

    private record SavedSection(
            UUID id,
            String name,
            boolean numbered,
            long priceMinorUnits,
            String currency,
            int capacity,
            int held,
            int sold) {}

    @Test
    void createsTheInventoryOfTheShow() {
        publish(message());

        awaitDelivery();
        assertInventory();
        assertPolicy(1);
    }

    @Test
    void aRepeatedMessageCreatesOneInventory() throws Exception {
        var message = message();

        Race.run(6, () -> publish(message));
        awaitDelivery();
        publish(message);

        awaitDelivery();
        assertInventory();
    }

    @Test
    void aNewPolicyChangesTheLimitAndTheOpening() {
        publish(message());
        awaitDelivery();

        publish(change(2));

        awaitDelivery();
        assertPolicy(2);
        assertInventory();
    }

    /** Each version has its own values, and the repeated one brings others. */
    @Test
    void anOldOrRepeatedPolicyDoesNothing() {
        publish(message());
        awaitDelivery();
        publish(change(3));
        awaitDelivery();

        publish(change(2));
        publish(new SalesPolicyChanged(headers(), show, new SalesPolicy(3, SALES_OPEN_AT, 99)));

        awaitDelivery();
        assertPolicy(3);
    }

    @Test
    void aPolicyThatArrivesBeforeItsShowIsNotLost() {
        publish(change(2));
        awaitDelivery();

        publish(message());

        awaitDelivery();
        assertPolicy(2);
        assertInventory();
    }

    @RepeatedTest(10)
    void theNewestPolicyWinsInAnyOrder() throws Exception {
        List<Callable<Boolean>> messages = new ArrayList<>();
        messages.add(() -> publish(message()));
        for (int version = 2; version <= 5; version++) {
            var change = change(version);
            messages.add(() -> publish(change));
        }
        Collections.shuffle(messages);

        Race.run(messages);

        awaitDelivery();
        assertPolicy(5);
        assertInventory();
    }

    private boolean publish(Object message) {
        transaction.executeWithoutResult(status -> events.publishEvent(message));
        return true;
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

    private void assertPolicy(int version) {
        assertThat(jdbc.sql("""
                                SELECT version, sales_open_at, max_tickets_per_buyer
                                FROM booking.sales_policy WHERE show_id = ?
                                """).param(show.value()).query(SavedPolicy.class).list())
                .containsExactly(new SavedPolicy(version, openingOf(version), limitOf(version)));
    }

    private static Instant openingOf(int version) {
        return SALES_OPEN_AT.plus(Duration.ofDays(version - 1L));
    }

    private static int limitOf(int version) {
        return 3 + version;
    }

    private SalesPolicyChanged change(int version) {
        return new SalesPolicyChanged(headers(), show, new SalesPolicy(version, openingOf(version), limitOf(version)));
    }

    private static MessageHeaders headers() {
        return new MessageHeaders(UUID.randomUUID(), Instant.parse("2026-12-24T18:30:00Z"), UUID.randomUUID());
    }

    private void assertInventory() {
        assertThat(jdbc.sql("SELECT title, venue, starts_at FROM booking.show WHERE id = ?")
                        .param(show.value())
                        .query(SavedShow.class)
                        .list())
                .containsExactly(new SavedShow("Example Show", "Example Venue", STARTS_AT));
        assertThat(jdbc.sql("""
                                SELECT s.id, s.section_id, s.row_label, s.number
                                FROM booking.seat s JOIN booking.section c ON c.id = s.section_id
                                WHERE c.show_id = ?
                                """).param(show.value()).query(SavedSeat.class).list())
                .containsExactlyInAnyOrder(
                        new SavedSeat(firstSeat.value(), numbered.value(), "A", 1),
                        new SavedSeat(secondSeat.value(), numbered.value(), "A", 2));
        assertThat(jdbc.sql("""
                                SELECT id, name, numbered, price_minor_units, currency, capacity, held, sold
                                FROM booking.section WHERE show_id = ?
                                """).param(show.value()).query(SavedSection.class).list())
                .containsExactlyInAnyOrder(
                        new SavedSection(numbered.value(), "Stalls", true, 9000, "EUR", 2, 0, 0),
                        new SavedSection(generalAdmission.value(), "Floor", false, 4500, "EUR", 500, 0, 0));
    }

    private ShowPublished message() {
        var seats = List.of(new Seat(firstSeat, "A", 1), new Seat(secondSeat, "A", 2));
        return new ShowPublished(
                headers(),
                show,
                "Example Show",
                "Example Venue",
                STARTS_AT,
                new SalesPolicy(1, openingOf(1), limitOf(1)),
                List.of(new NumberedSection(numbered, "Stalls", new Money(9000, EUR), seats)),
                List.of(new GeneralAdmissionSection(generalAdmission, "Floor", new Money(4500, EUR), 500)));
    }
}
