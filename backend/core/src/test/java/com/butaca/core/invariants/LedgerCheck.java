package com.butaca.core.invariants;

import static com.butaca.core.invariants.Invariants.uuids;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.payments.ProviderSimulator.Movement;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Invariants 2 and 3 against the ledger of the provider, which is the witness of what was really charged. It
 * is in another database too, so it takes two readings, and it only holds when nothing is on its way.
 */
public final class LedgerCheck {

    private final ModuleDatabases databases;
    private final ProviderSimulator simulator;

    public LedgerCheck(ModuleDatabases databases, ProviderSimulator simulator) {
        this.databases = databases;
        this.simulator = simulator;
    }

    /**
     * What our side says about an order.
     *
     * @param price empty if the payment was voided before anyone knew the amount
     */
    record Bill(OrderId order, String status, Optional<Money> price) {}

    /** Both invariants, with the price of the hold of each order. */
    public void assertOrdersMatch(ShowId... shows) {
        assertThat(wrongOrders(Arrays.asList(shows))).isEmpty();
    }

    /** Only invariant 2, for payments whose orders are not in Booking. */
    public void assertChargedOnce(ShowId... shows) {
        var bills = bills(databases.of(PAYMENTS), """
                SELECT order_id AS id, status, amount_minor_units AS price, currency
                FROM payments.payment
                WHERE show_id = ANY(:shows)
                """, Arrays.asList(shows));
        assertThat(bills).isNotEmpty();
        assertThat(bills.stream().flatMap(bill -> wrongCharges(bill, movementsOf(bill))))
                .isEmpty();
    }

    List<String> wrongOrders(Collection<ShowId> shows) {
        return orders(shows).stream()
                .flatMap(bill -> {
                    var movements = movementsOf(bill);
                    return Stream.concat(wrongCharges(bill, movements), wrongEnd(bill, movements));
                })
                .toList();
    }

    /** Only invariant 2, for orders that may never be over. */
    List<String> wrongChargesOfOrders(Collection<ShowId> shows) {
        return orders(shows).stream()
                .flatMap(bill -> wrongCharges(bill, movementsOf(bill)))
                .toList();
    }

    /**
     * What the provider was asked for and no order explains, which a check that starts from the orders cannot
     * see. Only for a test with a simulator and a database of its own.
     */
    List<String> purchasesWithoutAnOrder() {
        var references = simulator.references();
        var orders = databases
                .of(BOOKING)
                .sql("SELECT CAST(id AS text) FROM booking.order_process")
                .query(String.class)
                .set();
        return withoutAnOrder(references, orders).toList();
    }

    /** How many movements of each type there are. */
    Map<String, Long> totals(Collection<ShowId> shows) {
        return orders(shows).stream()
                .flatMap(bill -> movementsOf(bill).stream())
                .collect(groupingBy(Movement::type, TreeMap::new, counting()));
    }

    private List<Bill> orders(Collection<ShowId> shows) {
        return bills(databases.of(BOOKING), """
                SELECT o.id, o.status, h.quantity * h.unit_price_minor_units AS price, h.currency
                FROM booking.order_process o
                JOIN booking.seat_hold h ON h.id = o.hold_id
                JOIN booking.section s ON s.id = h.section_id
                WHERE s.show_id = ANY(:shows)
                """, shows);
    }

    private List<Movement> movementsOf(Bill bill) {
        return simulator.movements(bill.order());
    }

    private static List<Bill> bills(JdbcClient jdbc, String sql, Collection<ShowId> shows) {
        return jdbc.sql(sql)
                .param("shows", uuids(shows.stream().map(ShowId::value)))
                .query(LedgerCheck::bill)
                .list();
    }

    private static Bill bill(ResultSet row, int rowNumber) throws SQLException {
        @Nullable String currency = row.getString("currency");
        return new Bill(
                new OrderId(row.getObject("id", UUID.class)),
                row.getString("status"),
                currency == null
                        ? Optional.empty()
                        : Optional.of(new Money(row.getLong("price"), Currency.getInstance(currency))));
    }

    /** Invariant 2: one charge at most, and for the price of the order, like everything else that moved. */
    static Stream<String> wrongCharges(Bill bill, List<Movement> movements) {
        List<String> wrong = new ArrayList<>();
        if (movements.stream()
                        .filter(movement -> movement.type().equals("CHARGE"))
                        .count()
                > 1) {
            wrong.add("Invariant 2: more than one charge. " + bill + " has " + movements);
        }
        if (!movements.stream().allMatch(movement -> bill.price().equals(Optional.of(movement.amount())))) {
            wrong.add("Invariant 2: another amount. " + bill + " has " + movements);
        }
        return wrong.stream();
    }

    /** Invariant 3: a charge without an order can end neither in tickets nor in a refund. */
    static Stream<String> withoutAnOrder(List<String> references, Set<String> orders) {
        return references.stream()
                .filter(reference -> !orders.contains(reference))
                .map(reference ->
                        "Invariant 3: the provider has a purchase of an order that does not exist: " + reference);
    }

    /** Invariant 3: every charge ended in tickets or a refund, and every other authorization in a release. */
    static Stream<String> wrongEnd(Bill bill, List<Movement> movements) {
        var types = movements.stream().map(Movement::type).toList();
        boolean right = switch (bill.status()) {
            case "COMPLETED" -> types.equals(List.of("HOLD", "CHARGE"));
            case "REFUNDED" -> types.equals(List.of("HOLD", "CHARGE", "REFUND"));
            // The provider may have reserved the funds or not
            case "CANCELLED" -> types.isEmpty() || types.equals(List.of("HOLD", "RELEASE"));
            default -> false;
        };
        return right ? Stream.empty() : Stream.of("Invariant 3: not over. " + bill + " has " + movements);
    }
}
