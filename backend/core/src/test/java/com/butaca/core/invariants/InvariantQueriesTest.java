package com.butaca.core.invariants;

import static com.butaca.core.invariants.InvariantRule.ALWAYS_1_HOLDS_OF_ORDERS;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_1_SEATS_OF_EACH_HOLD;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_1_SEAT_HOLDERS;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_1_SECTION_COUNTERS;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_2_ONE_CHARGE_PER_ORDER;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_3_PAYMENTS_HAVE_AN_ORDER;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_3_TICKETS_HAVE_AN_ORDER;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_3_TICKETS_OF_FINISHED_ORDERS;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_4_ENTRIES;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_4_ONE_TICKET_PER_SEAT;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_5_ENDED_HOLDS_HAVE_NO_SEATS;
import static com.butaca.core.invariants.InvariantRule.ALWAYS_8_PURCHASE_LIMIT;
import static com.butaca.core.invariants.InvariantRule.SETTLED_3_NO_PAYMENT_IN_LIMBO;
import static com.butaca.core.invariants.InvariantRule.SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT;
import static com.butaca.core.invariants.InvariantRule.SETTLED_5_NO_OVERDUE_HOLDS;
import static com.butaca.core.invariants.InvariantRule.SETTLED_5_STOCK;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static com.butaca.core.programs.ButacaModule.TICKETING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.butaca.core.PostgresTestConfiguration;
import com.butaca.core.invariants.Invariants.Violation;
import com.butaca.core.programs.ButacaModule;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Every rule finds what it looks for, and the others find nothing that is not wrong. Each test damages a
 * healthy show by hand, without the constraints that prevent it, in a transaction that it undoes.
 *
 * <p>Each module has a database of its own, with only its tables. So a statement that reads the tables of
 * another module fails here, although today they are all in the same database.
 */
class InvariantQueriesTest {

    private static final int LIMIT = 4;
    private static final CheckedShow SHOW = new CheckedShow(new ShowId(UUID.fromString(id(1))), LIMIT);

    private static final PostgreSQLContainer POSTGRES = PostgresTestConfiguration.newPostgres();
    /** One connection to each database, whose transaction is never committed. */
    private static final Map<ButacaModule, SingleConnectionDataSource> CONNECTIONS = new EnumMap<>(ButacaModule.class);

    private final ModuleDatabases databases = new ModuleDatabases(CONNECTIONS.entrySet().stream()
            .collect(Collectors.toMap(Map.Entry::getKey, entry -> JdbcClient.create(entry.getValue()))));
    private final Invariants invariants = new Invariants(databases);

    @BeforeAll
    static void createDatabases() throws SQLException {
        POSTGRES.start();
        for (var module : List.of(BOOKING, PAYMENTS, TICKETING)) {
            try (var admin = POSTGRES.createConnection("");
                    var statement = admin.createStatement()) {
                statement.execute("CREATE DATABASE only_" + module.schema());
            }
            String url = POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/only_" + module.schema());
            Flyway.configure()
                    .dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword())
                    .locations("classpath:db/migration/" + module.schema())
                    .load()
                    .migrate();
            var connection = new SingleConnectionDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword(), true);
            connection.setAutoCommit(false);
            CONNECTIONS.put(module, connection);
        }
    }

    @AfterAll
    static void stop() {
        CONNECTIONS.values().forEach(SingleConnectionDataSource::destroy);
        POSTGRES.stop();
    }

    @BeforeEach
    void createTheHealthyShow() {
        CONNECTIONS
                .keySet()
                .forEach(module -> execute(module, InvariantRule.read("example/" + module.schema() + ".sql")));
    }

    @AfterEach
    void undo() {
        CONNECTIONS.keySet().forEach(module -> execute(module, "ROLLBACK"));
    }

    private static void execute(ButacaModule module, String sql) {
        new JdbcTemplate(CONNECTIONS.get(module)).execute(sql);
    }

    private static void apply(Damage damage) {
        execute(damage.module(), damage.sql);
    }

    /** The statements, and everything that is wrong after them. The first query is the one under test. */
    private enum Damage {
        A_PLACE_HELD_BY_NOBODY(
                "UPDATE booking.section SET held = held + 1 WHERE id = '%s'".formatted(id(11)),
                ALWAYS_1_SECTION_COUNTERS,
                SETTLED_5_STOCK),
        A_PLACE_SOLD_TWICE(
                "UPDATE booking.section SET sold = sold - 1 WHERE id = '%s'".formatted(id(11)),
                ALWAYS_1_SECTION_COUNTERS,
                SETTLED_5_STOCK),
        A_SECTION_OVER_ITS_CAPACITY("""
                ALTER TABLE booking.section DROP CONSTRAINT section_within_capacity;
                UPDATE booking.section SET capacity = 2 WHERE id = '%s'
                """.formatted(id(11)), ALWAYS_1_SECTION_COUNTERS),
        A_NUMBERED_SECTION_WITH_COUNTERS(
                "UPDATE booking.section SET held = 1 WHERE id = '%s'".formatted(id(12)),
                ALWAYS_1_SECTION_COUNTERS,
                SETTLED_5_STOCK),
        A_SOLD_SEAT_THAT_IS_FREE(
                "UPDATE booking.seat SET hold_id = NULL WHERE id = '%s'".formatted(id(21)),
                ALWAYS_1_SEAT_HOLDERS,
                SETTLED_5_STOCK),
        A_SEAT_TAKEN_BY_A_HOLD_WITHOUT_IT("""
                UPDATE booking.seat SET hold_id = NULL WHERE id = '%s';
                UPDATE booking.seat SET hold_id = '%s' WHERE id = '%s'
                """.formatted(id(21), id(32), id(23)), ALWAYS_1_SEAT_HOLDERS),
        TWO_HOLDS_WITH_ONE_SEAT(
                """
                UPDATE booking.seat_hold SET status = 'ACTIVE', expires_at = now() + INTERVAL '1 hour' WHERE id = '%s';
                UPDATE booking.held_seat SET seat_id = '%s' WHERE hold_id = '%s';
                DELETE FROM booking.order_process WHERE hold_id = '%s';
                UPDATE booking.buyer_allowance SET tickets = 3 WHERE buyer_id = '%s'
                """.formatted(id(34), id(21), id(34), id(34), id(52)),
                ALWAYS_1_SEAT_HOLDERS,
                SETTLED_5_STOCK,
                // The one of the order that is no longer there
                ALWAYS_3_PAYMENTS_HAVE_AN_ORDER),
        A_SEAT_OF_ANOTHER_SECTION(
                "UPDATE booking.seat SET section_id = '%s' WHERE id = '%s'".formatted(id(11), id(21)),
                ALWAYS_1_SEAT_HOLDERS,
                SETTLED_5_STOCK),
        A_HOLD_WITH_TOO_MANY_SEATS(
                """
                INSERT INTO booking.held_seat (hold_id, seat_id) VALUES ('%s', '%s');
                UPDATE booking.seat SET hold_id = '%s' WHERE id = '%s'
                """.formatted(id(32), id(24), id(32), id(24)), ALWAYS_1_SEATS_OF_EACH_HOLD, SETTLED_5_STOCK),
        A_COMPLETED_ORDER_WHOSE_PLACES_ARE_ONLY_LOCKED("""
                UPDATE booking.seat_hold SET status = 'LOCKED' WHERE id = '%s';
                UPDATE booking.section SET held = held + 2, sold = sold - 2 WHERE id = '%s'
                """.formatted(id(31), id(11)), ALWAYS_1_HOLDS_OF_ORDERS),
        TWO_CHARGES("""
                ALTER TABLE payments.attempt DROP CONSTRAINT attempt_payment_operation;
                INSERT INTO payments.attempt (payment_id, operation, status, next_check_at)
                VALUES ('%s', 'CAPTURE', 'APPROVED', now())
                """.formatted(id(61)), ALWAYS_2_ONE_CHARGE_PER_ORDER),
        TWO_PAYMENTS(
                """
                ALTER TABLE payments.payment DROP CONSTRAINT payment_order;
                UPDATE payments.payment SET order_id = '%s' WHERE id = '%s'
                """.formatted(id(41), id(62)),
                ALWAYS_2_ONE_CHARGE_PER_ORDER,
                ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED,
                SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT),
        TICKETS_WITHOUT_AN_APPROVED_CHARGE(
                "DELETE FROM payments.attempt WHERE payment_id = '%s' AND operation = 'CAPTURE'".formatted(id(61)),
                ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED),
        A_CHARGE_FOR_ANOTHER_PRICE(
                "UPDATE payments.payment SET amount_minor_units = 4500 WHERE id = '%s'".formatted(id(61)),
                ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED,
                SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT),
        A_CHARGE_IN_ANOTHER_CURRENCY(
                "UPDATE payments.payment SET currency = 'USD' WHERE id = '%s'".formatted(id(61)),
                ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED,
                SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT),
        A_REFUND_FOR_ANOTHER_PRICE(
                "UPDATE payments.payment SET amount_minor_units = 9000 WHERE id = '%s'".formatted(id(64)),
                SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT),
        TICKETS_WITHOUT_A_PAYMENT(
                """
                DELETE FROM payments.attempt WHERE payment_id = '%s';
                DELETE FROM payments.payment WHERE id = '%s'
                """.formatted(id(61), id(61)),
                ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED,
                SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT),
        A_MISSING_TICKET(
                "DELETE FROM ticketing.ticket WHERE id = '%s'".formatted(id(72)), ALWAYS_3_TICKETS_OF_FINISHED_ORDERS),
        A_TICKET_OF_A_REFUNDED_ORDER(
                "UPDATE ticketing.ticket SET order_id = '%s' WHERE id IN ('%s', '%s')"
                        .formatted(id(44), id(71), id(72)),
                ALWAYS_3_TICKETS_OF_FINISHED_ORDERS),
        A_TICKET_OF_ANOTHER_SEAT(
                "UPDATE ticketing.ticket SET seat_id = '%s' WHERE id = '%s'".formatted(id(23), id(73)),
                ALWAYS_3_TICKETS_OF_FINISHED_ORDERS),
        A_CHARGE_FOR_ANOTHER_SHOW(
                "UPDATE payments.payment SET show_id = '%s' WHERE id = '%s'".formatted(id(2), id(61)),
                ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED,
                SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT),
        A_TICKET_FOR_ANOTHER_SHOW(
                "UPDATE ticketing.ticket SET show_id = '%s' WHERE id = '%s'".formatted(id(2), id(72)),
                ALWAYS_3_TICKETS_OF_FINISHED_ORDERS),
        A_PAYMENT_WITHOUT_AN_ORDER("""
                INSERT INTO payments.payment (order_id, show_id, amount_minor_units, currency, status, correlation_id)
                VALUES ('%s', '%s', 4500, 'EUR', 'DECLINED', gen_random_uuid())
                """.formatted(id(49), id(1)), ALWAYS_3_PAYMENTS_HAVE_AN_ORDER),
        A_TICKET_WITHOUT_AN_ORDER("""
                INSERT INTO ticketing.ticket (order_id, position, buyer_id, show_id, show_title, venue, show_starts_at,
                                              section_name, attendee_name, status)
                SELECT '%s', 1, buyer_id, show_id, show_title, venue, show_starts_at, section_name, attendee_name, status
                FROM ticketing.ticket WHERE id = '%s'
                """.formatted(id(49), id(72)), ALWAYS_3_TICKETS_HAVE_AN_ORDER),
        AN_ENTRY_WITHOUT_A_DEVICE("""
                ALTER TABLE ticketing.ticket DROP CONSTRAINT ticket_check_in_only_if_used;
                UPDATE ticketing.ticket SET checked_in_device_id = NULL WHERE id = '%s'
                """.formatted(id(71)), ALWAYS_4_ENTRIES),
        AN_ENTRY_WITH_A_VALID_TICKET("""
                ALTER TABLE ticketing.ticket DROP CONSTRAINT ticket_check_in_only_if_used;
                UPDATE ticketing.ticket SET status = 'VALID' WHERE id = '%s'
                """.formatted(id(71)), ALWAYS_4_ENTRIES),
        TWO_TICKETS_OF_ONE_SEAT("""
                ALTER TABLE ticketing.ticket DROP CONSTRAINT ticket_show_seat;
                UPDATE ticketing.ticket SET seat_id = '%s' WHERE id = '%s'
                """.formatted(id(21), id(74)), ALWAYS_4_ONE_TICKET_PER_SEAT),
        A_REFUNDED_SEAT_THAT_NOBODY_RETURNED(
                "UPDATE booking.seat SET hold_id = '%s' WHERE id = '%s'".formatted(id(34), id(23)),
                ALWAYS_5_ENDED_HOLDS_HAVE_NO_SEATS,
                ALWAYS_1_SEAT_HOLDERS,
                SETTLED_5_STOCK),
        AN_ALLOWANCE_THAT_NOBODY_RETURNED(
                "UPDATE booking.buyer_allowance SET tickets = 1 WHERE buyer_id = '%s'".formatted(id(53)),
                ALWAYS_8_PURCHASE_LIMIT),
        A_BUYER_WITHOUT_AN_ALLOWANCE(
                "DELETE FROM booking.buyer_allowance WHERE buyer_id = '%s'".formatted(id(52)), ALWAYS_8_PURCHASE_LIMIT),
        A_BUYER_OVER_THE_LIMIT("""
                UPDATE booking.seat_hold SET quantity = 3 WHERE id = '%s';
                UPDATE booking.section SET held = 3 WHERE id = '%s';
                UPDATE booking.buyer_allowance SET tickets = 5 WHERE buyer_id = '%s'
                """.formatted(id(33), id(11), id(51)), ALWAYS_8_PURCHASE_LIMIT),
        AN_ORDER_THAT_NEVER_ENDED(
                "UPDATE booking.order_process SET status = 'VOIDING' WHERE id = '%s'".formatted(id(45)),
                SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT,
                ALWAYS_1_HOLDS_OF_ORDERS),
        A_CHARGE_WITHOUT_TICKETS_OR_REFUND(
                "UPDATE payments.payment SET status = 'CAPTURED' WHERE id = '%s'".formatted(id(64)),
                SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT),
        A_REQUEST_WITHOUT_A_RESULT(
                "UPDATE payments.attempt SET status = 'UNKNOWN' WHERE payment_id = '%s' AND operation = 'REFUND'"
                        .formatted(id(64)),
                SETTLED_3_NO_PAYMENT_IN_LIMBO),
        FUNDS_THAT_STAY_RESERVED(
                "UPDATE payments.payment SET status = 'AUTHORIZED' WHERE id = '%s'".formatted(id(65)),
                SETTLED_3_NO_PAYMENT_IN_LIMBO,
                SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT),
        A_HOLD_THAT_NEVER_EXPIRED(
                "UPDATE booking.seat_hold SET expires_at = now() WHERE id = '%s'".formatted(id(33)),
                SETTLED_5_NO_OVERDUE_HOLDS,
                SETTLED_5_STOCK),
        PLACES_LOCKED_BY_A_CANCELLED_ORDER(
                """
                UPDATE booking.seat_hold SET status = 'LOCKED' WHERE id = '%s';
                UPDATE booking.section SET held = held + 1 WHERE id = '%s';
                UPDATE booking.buyer_allowance SET tickets = 1 WHERE buyer_id = '%s'
                """.formatted(id(36), id(11), id(53)), SETTLED_5_STOCK, ALWAYS_1_HOLDS_OF_ORDERS);

        private final String sql;
        private final List<InvariantRule> found;

        Damage(String sql, InvariantRule... found) {
            this.sql = sql;
            this.found = List.of(found);
        }

        /** The only one whose tables it touches. */
        ButacaModule module() {
            var touched = Arrays.stream(ButacaModule.values())
                    .filter(module -> sql.contains(" " + module.schema() + "."))
                    .toList();
            assertThat(touched).hasSize(1);
            return touched.getFirst();
        }
    }

    /** The ids of the healthy show end in a number that says what they are. */
    private static String id(int number) {
        return "00000000-0000-0000-0000-0000000000%02d".formatted(number);
    }

    @ParameterizedTest
    @EnumSource
    void findsTheDamageAndNothingElse(Damage damage) {
        apply(damage);

        var once = invariants.brokenOnceSettled(List.of(SHOW));
        assertThat(once).extracting(Violation::rule).containsExactlyInAnyOrderElementsOf(damage.found);
        assertThat(invariants.broken(List.of(SHOW)))
                .extracting(Violation::rule)
                .containsExactlyInAnyOrderElementsOf(
                        damage.found.stream().filter(InvariantRule::holdsAlways).toList());
    }

    @Test
    void aHealthyShowHasNothingWrong() {
        invariants.assertHoldOnceSettled(SHOW);
    }

    @Test
    void onlyTheGivenShowsAreChecked() {
        for (Damage damage : List.of(Damage.A_MISSING_TICKET, Damage.A_BUYER_WITHOUT_AN_ALLOWANCE)) {
            apply(damage);
        }
        var another = CheckedShow.withoutBooking(new ShowId(UUID.randomUUID()));

        invariants.assertHoldOnceSettled(another);
        assertThatThrownBy(() -> invariants.assertHold(another, SHOW)).isInstanceOf(AssertionError.class);
    }

    /** The message is all that a failure of a random run leaves. */
    @Test
    void theFailureShowsTheWrongRows() {
        apply(Damage.AN_ALLOWANCE_THAT_NOBODY_RETURNED);

        assertThatThrownBy(() -> invariants.assertHold(SHOW))
                .hasMessageContaining("always-8-purchase-limit found 1 wrong rows")
                .hasMessageContaining("buyer_id=" + id(53))
                .hasMessageContaining("tickets_of_the_holds=0");
    }

    /** Without Payments, an order is completed and has no payment. */
    @Test
    void aRuleIsLeftOutWithoutTheModulesThatItNeeds() {
        apply(Damage.TICKETS_WITHOUT_A_PAYMENT);

        new Invariants(databases.only(BOOKING, TICKETING)).assertHoldOnceSettled(SHOW);
    }

    @Test
    void everyRuleHasADamageAndEveryFileARule() throws IOException {
        assertThat(Arrays.stream(Damage.values()).map(damage -> damage.found.getFirst()))
                .containsOnly(InvariantRule.values());
        var files = new PathMatchingResourcePatternResolver().getResources("classpath:invariants/*.sql");
        assertThat(files)
                .extracting(org.springframework.core.io.Resource::getFilename)
                .containsExactlyInAnyOrderElementsOf(Arrays.stream(InvariantRule.values())
                        .filter(InvariantRule::isOneStatement)
                        .map(InvariantRule::fileName)
                        .toList());
    }

    /**
     * Between the two readings, an order ends and another one starts, is paid and ends. With the readings in
     * the other order, each of these rules would find an error that does not exist.
     */
    @ParameterizedTest
    @EnumSource(
            names = {
                "ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED",
                "ALWAYS_3_TICKETS_OF_FINISHED_ORDERS",
                "ALWAYS_3_PAYMENTS_HAVE_AN_ORDER",
                "ALWAYS_3_TICKETS_HAVE_AN_ORDER"
            })
    void whatHappensBetweenTwoReadingsIsNotAnError(InvariantRule rule) {
        CONNECTIONS.keySet().forEach(module -> execute(module, "SAVEPOINT ended"));
        execute(BOOKING, """
                UPDATE booking.order_process SET status = 'CAPTURING' WHERE id = '%s';
                DELETE FROM booking.order_process WHERE id = '%s'
                """.formatted(id(41), id(42)));
        execute(PAYMENTS, """
                UPDATE payments.payment SET status = 'CAPTURING' WHERE id = '%s';
                DELETE FROM payments.attempt WHERE payment_id = '%s';
                DELETE FROM payments.payment WHERE id = '%s'
                """.formatted(id(61), id(62), id(62)));
        execute(TICKETING, "DELETE FROM ticketing.ticket");
        var readings = new AtomicInteger();
        var inMotion = new ModuleDatabases(Map.of()) {
            @Override
            public JdbcClient of(ButacaModule module) {
                if (readings.incrementAndGet() == 2) {
                    CONNECTIONS.keySet().forEach(each -> execute(each, "ROLLBACK TO SAVEPOINT ended"));
                }
                return databases.of(module);
            }
        };

        assertThat(rule.wrongRows(inMotion, List.of(SHOW))).isEmpty();

        assertThat(readings).hasValue(2);
    }

    /** With both shows checked together, as the random purchases do. */
    @Test
    void anOrderOfOneShowDoesNotExplainWhatAnotherShowHas() {
        apply(Damage.A_CHARGE_FOR_ANOTHER_SHOW);
        apply(Damage.A_TICKET_FOR_ANOTHER_SHOW);
        var another = CheckedShow.withoutBooking(new ShowId(UUID.fromString(id(2))));

        assertThat(invariants.broken(List.of(SHOW, another)))
                .extracting(Violation::rule)
                .contains(ALWAYS_3_PAYMENTS_HAVE_AN_ORDER, ALWAYS_3_TICKETS_HAVE_AN_ORDER);
    }

    @Test
    void anInventedOrderOnlyCountsInItsShow() {
        apply(Damage.A_TICKET_WITHOUT_AN_ORDER);
        var another = CheckedShow.withoutBooking(new ShowId(UUID.fromString(id(2))))
                .withInventedOrder(new OrderId(UUID.fromString(id(49))));

        assertThatThrownBy(() -> invariants.assertHold(SHOW, another)).isInstanceOf(AssertionError.class);
    }

    /** Only the order that the test names. */
    @Test
    void theTicketsOfAnInventedOrderAreNotAnError() {
        apply(Damage.A_TICKET_WITHOUT_AN_ORDER);

        invariants.assertHoldOnceSettled(SHOW.withInventedOrder(new OrderId(UUID.fromString(id(49)))));

        var another = SHOW.withInventedOrder(new OrderId(UUID.randomUUID()));
        assertThatThrownBy(() -> invariants.assertHold(another)).isInstanceOf(AssertionError.class);
    }
}
