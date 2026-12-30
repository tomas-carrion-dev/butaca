package com.butaca.core.invariants;

import static com.butaca.core.invariants.Invariants.uuids;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static com.butaca.core.programs.ButacaModule.TICKETING;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toSet;

import com.butaca.core.programs.ModuleDatabases;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;

/**
 * The rules about two modules. Each one may have its own database, so there are two readings and never one
 * moment: others write between them.
 *
 * <p>That is why the order of the readings matters in a rule that always holds. The first one is of what
 * happens last. An order is completed after its charge and its tickets, so whoever sees it completed finds
 * them later. An order exists before its payment and its tickets, so whoever sees them finds it later.
 */
final class ModuleComparison {

    private static final String ORDERS = InvariantRule.read("readings/orders.sql");
    private static final String PAYMENTS_OF_ORDERS = InvariantRule.read("readings/payments.sql");
    private static final String TICKETS_OF_ORDERS = InvariantRule.read("readings/tickets.sql");

    private ModuleComparison() {}

    /** @param price the one of its hold */
    private record Order(
            UUID id,
            UUID showId,
            String status,
            @Nullable String failureReason,
            int quantity,
            long price,
            String currency,
            boolean numbered,
            Set<UUID> seats) {

        private static Order of(ResultSet row, int rowNumber) throws SQLException {
            return new Order(
                    row.getObject("id", UUID.class),
                    row.getObject("show_id", UUID.class),
                    row.getString("status"),
                    row.getString("failure_reason"),
                    row.getInt("quantity"),
                    row.getLong("price"),
                    row.getString("currency"),
                    row.getBoolean("numbered"),
                    Set.of((UUID[]) row.getArray("seats").getArray()));
        }

        boolean hasPlaceOf(Ticket ticket) {
            return showId.equals(ticket.showId()) && hasSeatOf(ticket);
        }

        private boolean hasSeatOf(Ticket ticket) {
            return numbered ? ticket.seatId() != null && seats.contains(ticket.seatId()) : ticket.seatId() == null;
        }
    }

    /**
     * @param amount null, as the currency, if it was voided before its authorization
     * @param charged whether the provider approved a capture
     */
    private record Payment(
            UUID orderId,
            UUID showId,
            String status,
            @Nullable Long amount,
            @Nullable String currency,
            boolean charged) {}

    private record Ticket(
            UUID orderId, UUID showId, @Nullable UUID seatId) {}

    /** An order of one show does not explain a payment or a ticket of another one. */
    private record OrderOfShow(UUID showId, UUID orderId) {}

    /** Invariant 3: a completed order is charged, for the price of its hold. */
    static List<Map<String, Object>> completedOrdersAreCharged(ModuleDatabases databases, List<CheckedShow> shows) {
        var orders = orders(databases, shows).stream()
                .filter(order -> order.status().equals("COMPLETED"))
                .toList();
        return wrongPayments(
                orders,
                payments(databases, shows, orders),
                (order, payment) -> payment != null
                        && payment.showId().equals(order.showId())
                        && payment.status().equals("CAPTURED")
                        && payment.charged()
                        && Objects.equals(payment.amount(), order.price())
                        && order.currency().equals(payment.currency()));
    }

    /**
     * Invariant 3: every order reached a final state, and it is the one of its payment, for the price of its
     * hold. A payment that was voided before its authorization has no amount.
     */
    static List<Map<String, Object>> ordersMatchTheirPayment(ModuleDatabases databases, List<CheckedShow> shows) {
        var orders = orders(databases, shows);
        return wrongPayments(
                orders,
                payments(databases, shows, orders),
                (order, payment) -> payment != null
                        && payment.showId().equals(order.showId())
                        && payment.status().equals(paymentOfAnEnded(order))
                        && (payment.amount() == null || payment.amount() == order.price())
                        && (payment.currency() == null || payment.currency().equals(order.currency())));
    }

    private static String paymentOfAnEnded(Order order) {
        return switch (order.status()) {
            case "COMPLETED" -> "CAPTURED";
            case "REFUNDED" -> "REFUNDED";
            case "CANCELLED" ->
                switch (String.valueOf(order.failureReason())) {
                    case "PAYMENT_DECLINED" -> "DECLINED";
                    case "PAYMENT_UNAVAILABLE" -> "UNAVAILABLE";
                    default -> "VOIDED";
                };
            default -> "none, because the order is not over";
        };
    }

    private interface Match {
        boolean isRight(Order order, @Nullable Payment payment);
    }

    /** An order without a payment is compared with null, and one with two with each of them. */
    private static List<Map<String, Object>> wrongPayments(List<Order> orders, List<Payment> payments, Match match) {
        var byOrder = payments.stream().collect(groupingBy(Payment::orderId));
        return orders.stream()
                .flatMap(order -> byOrder.containsKey(order.id())
                        ? byOrder.get(order.id()).stream()
                                .filter(payment -> !match.isRight(order, payment))
                                .map(payment -> row("order", order, "payment", payment))
                        : match.isRight(order, null)
                                ? Stream.<Map<String, Object>>empty()
                                : Stream.of(row("order", order, "payment", "none")))
                .toList();
    }

    /** Invariant 3: a completed order has one ticket for each of its places, and no other ended order has any. */
    static List<Map<String, Object>> ticketsOfFinishedOrders(ModuleDatabases databases, List<CheckedShow> shows) {
        var orders = orders(databases, shows);
        var byOrder = tickets(databases, shows, orders).stream().collect(groupingBy(Ticket::orderId));
        return orders.stream()
                .filter(order -> !hasItsTickets(order, byOrder.getOrDefault(order.id(), List.of())))
                .map(order -> row("order", order, "tickets", byOrder.getOrDefault(order.id(), List.of())))
                .toList();
    }

    private static boolean hasItsTickets(Order order, List<Ticket> tickets) {
        return switch (order.status()) {
            case "COMPLETED" ->
                tickets.size() == order.quantity() && tickets.stream().allMatch(order::hasPlaceOf);
            case "CANCELLED", "REFUNDED" -> tickets.isEmpty();
            default -> true;
        };
    }

    /** Invariant 3: nobody pays for an order that does not exist, or that is of another show. */
    static List<Map<String, Object>> paymentsHaveAnOrder(ModuleDatabases databases, List<CheckedShow> shows) {
        var payments = payments(databases, shows, List.of());
        var known = ordersOfShows(databases, shows).collect(toSet());
        return payments.stream()
                .filter(payment -> !known.contains(new OrderOfShow(payment.showId(), payment.orderId())))
                .map(payment -> Map.<String, Object>of("payment without an order", payment))
                .toList();
    }

    /** Invariant 3: the same for the tickets, except the ones that the test invented for that show. */
    static List<Map<String, Object>> ticketsHaveAnOrder(ModuleDatabases databases, List<CheckedShow> shows) {
        var tickets = tickets(databases, shows, List.of());
        var invented = shows.stream()
                .flatMap(show -> show.inventedOrders().stream()
                        .map(order -> new OrderOfShow(show.id().value(), order.value())));
        var known = Stream.concat(ordersOfShows(databases, shows), invented).collect(toSet());
        return tickets.stream()
                .filter(ticket -> !known.contains(new OrderOfShow(ticket.showId(), ticket.orderId())))
                .map(ticket -> Map.<String, Object>of("ticket without an order", ticket))
                .toList();
    }

    private static Stream<OrderOfShow> ordersOfShows(ModuleDatabases databases, List<CheckedShow> shows) {
        return orders(databases, shows).stream().map(order -> new OrderOfShow(order.showId(), order.id()));
    }

    private static List<Order> orders(ModuleDatabases databases, List<CheckedShow> shows) {
        return statement(databases.of(BOOKING), ORDERS, shows, List.of())
                .query(Order::of)
                .list();
    }

    private static List<Payment> payments(ModuleDatabases databases, List<CheckedShow> shows, List<Order> orders) {
        return statement(databases.of(PAYMENTS), PAYMENTS_OF_ORDERS, shows, orders)
                .query(Payment.class)
                .list();
    }

    private static List<Ticket> tickets(ModuleDatabases databases, List<CheckedShow> shows, List<Order> orders) {
        return statement(databases.of(TICKETING), TICKETS_OF_ORDERS, shows, orders)
                .query(Ticket.class)
                .list();
    }

    private static StatementSpec statement(JdbcClient jdbc, String sql, List<CheckedShow> shows, List<Order> orders) {
        return jdbc.sql(sql)
                .param("shows", uuids(shows.stream().map(show -> show.id().value())))
                .param("orders", uuids(orders.stream().map(Order::id)));
    }

    private static Map<String, Object> row(String first, Object one, String second, Object other) {
        return new TreeMap<>(Map.of(first, one, second, other));
    }
}
