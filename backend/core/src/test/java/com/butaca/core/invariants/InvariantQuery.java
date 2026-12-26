package com.butaca.core.invariants;

import static com.butaca.core.invariants.Invariants.Module.BOOKING;
import static com.butaca.core.invariants.Invariants.Module.PAYMENTS;
import static com.butaca.core.invariants.Invariants.Module.TICKETING;
import static com.butaca.core.invariants.Invariants.uuids;

import com.butaca.core.invariants.Invariants.Module;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;

/**
 * One rule, written in SQL apart from the code that it checks. It reads the tables of several modules
 * together, which only a check may do. The rows that it finds are wrong.
 *
 * <p>The name is the one of its file, and says the invariant. It also says when the rule holds: always, also
 * in the middle of a purchase, or once everything is settled and nothing is on its way.
 */
enum InvariantQuery {
    ALWAYS_1_SECTION_COUNTERS(BOOKING),
    ALWAYS_1_SEAT_HOLDERS(BOOKING),
    ALWAYS_1_SEATS_OF_EACH_HOLD(BOOKING),
    ALWAYS_1_HOLDS_OF_ORDERS(BOOKING),
    ALWAYS_2_ONE_CHARGE_PER_ORDER(PAYMENTS),
    ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED(BOOKING, PAYMENTS),
    ALWAYS_3_TICKETS_OF_FINISHED_ORDERS(BOOKING, TICKETING),
    ALWAYS_4_ENTRIES(TICKETING),
    ALWAYS_4_ONE_TICKET_PER_SEAT(TICKETING),
    ALWAYS_5_ENDED_HOLDS_HAVE_NO_SEATS(BOOKING),
    ALWAYS_8_PURCHASE_LIMIT(BOOKING),
    SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT(BOOKING, PAYMENTS),
    SETTLED_3_NO_PAYMENT_IN_LIMBO(PAYMENTS),
    SETTLED_5_NO_OVERDUE_HOLDS(BOOKING),
    SETTLED_5_STOCK(BOOKING);

    private final Set<Module> modules;
    private final String sql;

    InvariantQuery(Module... modules) {
        this.modules = Set.of(modules);
        this.sql = read(fileName());
    }

    String fileName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-') + ".sql";
    }

    boolean holdsAlways() {
        return name().startsWith("ALWAYS");
    }

    boolean needsOnly(Set<Module> available) {
        return available.containsAll(modules);
    }

    /** What is wrong in these shows. One statement, so it sees one moment while others write. */
    List<Map<String, Object>> wrongRows(JdbcClient jdbc, List<CheckedShow> shows) {
        return jdbc.sql(sql)
                .param("shows", uuids(shows.stream().map(show -> show.id().value())))
                .param(
                        "limits",
                        new SqlArrayValue(
                                "int4",
                                shows.stream().map(CheckedShow::highestLimit).toArray()))
                .query()
                .listOfRows();
    }

    private static String read(String file) {
        try {
            return new ClassPathResource("invariants/" + file).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
