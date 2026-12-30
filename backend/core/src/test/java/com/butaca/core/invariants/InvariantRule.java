package com.butaca.core.invariants;

import static com.butaca.core.invariants.Invariants.uuids;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static com.butaca.core.programs.ButacaModule.TICKETING;

import com.butaca.core.programs.ButacaModule;
import com.butaca.core.programs.ModuleDatabases;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.support.SqlArrayValue;

/**
 * One rule, written apart from the code that it checks. If it is about one module, it is one SQL statement,
 * in the file with its name. If it is about two, {@link ModuleComparison} compares what each one says.
 *
 * <p>The name says the invariant. It also says when the rule holds: always, also in the middle of a purchase,
 * or once everything is settled and nothing is on its way.
 */
enum InvariantRule {
    ALWAYS_1_SECTION_COUNTERS(BOOKING),
    ALWAYS_1_SEAT_HOLDERS(BOOKING),
    ALWAYS_1_SEATS_OF_EACH_HOLD(BOOKING),
    ALWAYS_1_HOLDS_OF_ORDERS(BOOKING),
    ALWAYS_2_ONE_CHARGE_PER_ORDER(PAYMENTS),
    ALWAYS_3_COMPLETED_ORDERS_ARE_CHARGED(ModuleComparison::completedOrdersAreCharged, BOOKING, PAYMENTS),
    ALWAYS_3_TICKETS_OF_FINISHED_ORDERS(ModuleComparison::ticketsOfFinishedOrders, BOOKING, TICKETING),
    ALWAYS_3_PAYMENTS_HAVE_AN_ORDER(ModuleComparison::paymentsHaveAnOrder, BOOKING, PAYMENTS),
    ALWAYS_3_TICKETS_HAVE_AN_ORDER(ModuleComparison::ticketsHaveAnOrder, BOOKING, TICKETING),
    ALWAYS_4_ENTRIES(TICKETING),
    ALWAYS_4_ONE_TICKET_PER_SEAT(TICKETING),
    ALWAYS_5_ENDED_HOLDS_HAVE_NO_SEATS(BOOKING),
    ALWAYS_8_PURCHASE_LIMIT(BOOKING),
    SETTLED_3_ORDERS_MATCH_THEIR_PAYMENT(ModuleComparison::ordersMatchTheirPayment, BOOKING, PAYMENTS),
    SETTLED_3_NO_PAYMENT_IN_LIMBO(PAYMENTS),
    SETTLED_5_NO_OVERDUE_HOLDS(BOOKING),
    SETTLED_5_STOCK(BOOKING);

    private final Set<ButacaModule> modules;
    private final Check check;

    private interface Check {
        List<Map<String, Object>> wrongRows(ModuleDatabases databases, List<CheckedShow> shows);
    }

    /** One statement, so it sees one moment while others write. */
    InvariantRule(ButacaModule module) {
        this.modules = Set.of(module);
        String sql = read(fileName());
        this.check = (databases, shows) -> databases
                .of(module)
                .sql(sql)
                .param("shows", uuids(shows.stream().map(show -> show.id().value())))
                .param(
                        "limits",
                        new SqlArrayValue(
                                "int4",
                                shows.stream().map(CheckedShow::highestLimit).toArray()))
                .query()
                .listOfRows();
    }

    InvariantRule(Check comparison, ButacaModule... modules) {
        this.modules = Set.of(modules);
        this.check = comparison;
    }

    String ruleName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    String fileName() {
        return ruleName() + ".sql";
    }

    boolean isOneStatement() {
        return modules.size() == 1;
    }

    boolean holdsAlways() {
        return name().startsWith("ALWAYS");
    }

    boolean needsOnly(Set<ButacaModule> available) {
        return available.containsAll(modules);
    }

    /** What is wrong in these shows. */
    List<Map<String, Object>> wrongRows(ModuleDatabases databases, List<CheckedShow> shows) {
        return check.wrongRows(databases, shows);
    }

    static String read(String file) {
        try {
            return new ClassPathResource("invariants/" + file).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
