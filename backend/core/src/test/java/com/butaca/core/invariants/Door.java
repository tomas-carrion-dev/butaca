package com.butaca.core.invariants;

import static com.butaca.core.invariants.Invariants.uuids;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.TICKETING;

import com.butaca.core.booking.Race;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.core.ticketing.application.CheckInResult;
import com.butaca.core.ticketing.application.CheckInResult.Accepted;
import com.butaca.core.ticketing.application.CheckInResult.AlreadyUsed;
import com.butaca.core.ticketing.application.CheckInTicket;
import com.butaca.core.ticketing.application.FindCredential;
import com.butaca.core.ticketing.application.TicketId;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Lets people in, and remembers whom. Every ticket is shown on two devices at once and later on a third one. */
final class Door {

    private final RunningButaca butaca;
    private final ModuleDatabases databases;
    private final Queue<Paid> waiting = new ConcurrentLinkedQueue<>();
    private final Set<Entry> entries = ConcurrentHashMap.newKeySet();

    Door(RunningButaca butaca, ModuleDatabases databases) {
        this.butaca = butaca;
        this.databases = databases;
    }

    /** An order whose buyer wants to enter as soon as there are tickets. */
    record Paid(OrderId order, BuyerId buyer, ShowId show) {}

    private record Entry(UUID ticket, UUID device) {}

    void waitForTickets(Paid paid) {
        waiting.add(paid);
    }

    /** Everyone who already has tickets enters. The rest keep waiting, unless their order ended without any. */
    void open() {
        for (int turn = waiting.size(); turn > 0; turn--) {
            var paid = waiting.poll();
            if (paid == null) {
                return;
            }
            switch (statusOf(paid.order())) {
                case "COMPLETED" -> ticketsOf(paid.order()).forEach(ticket -> show(ticket, paid));
                case "CANCELLED", "REFUNDED" -> {
                    // There will never be a ticket
                }
                default -> waiting.add(paid);
            }
        }
    }

    private void show(TicketId ticket, Paid paid) {
        String code = butaca.call(
                TICKETING,
                application -> application
                        .getBean(FindCredential.class)
                        .find(ticket, paid.buyer())
                        .orElseThrow());
        try {
            Race.run(2, () -> scan(ticket, code, paid.show()));
        } catch (Exception e) {
            throw new IllegalStateException("The door failed", e);
        }
        scan(ticket, code, paid.show());
    }

    private boolean scan(TicketId ticket, String code, ShowId show) {
        var device = UUID.randomUUID();
        CheckInResult result = butaca.call(
                TICKETING,
                application -> application.getBean(CheckInTicket.class).checkIn(code, show, device));
        // After a stop the same device asks again, and learns that it had already let this person in
        boolean entered = result instanceof Accepted || result instanceof AlreadyUsed used && used.sameDevice();
        if (entered) {
            entries.add(new Entry(ticket.value(), device));
        } else if (!(result instanceof AlreadyUsed)) {
            throw new IllegalStateException("The door rejected a good ticket: " + result);
        }
        return entered;
    }

    private String statusOf(OrderId order) {
        return databases
                .of(BOOKING)
                .sql("SELECT status FROM booking.order_process WHERE id = ?")
                .param(order.value())
                .query(String.class)
                .single();
    }

    private List<TicketId> ticketsOf(OrderId order) {
        return databases
                .of(TICKETING)
                .sql("SELECT id FROM ticketing.ticket WHERE order_id = ?")
                .param(order.value())
                .query((row, _) -> new TicketId(row.getObject("id", UUID.class)))
                .list();
    }

    int entries() {
        return entries.size();
    }

    /** Invariant 4: the people who entered are exactly the used tickets, each one with the device that let it in. */
    List<String> wrongEntries(List<ShowId> shows) {
        var used = Set.copyOf(databases
                .of(TICKETING)
                .sql("""
                        SELECT id AS ticket, checked_in_device_id AS device
                        FROM ticketing.ticket
                        WHERE status = 'USED' AND show_id = ANY(:shows)
                        """)
                .param("shows", uuids(shows.stream().map(ShowId::value)))
                .query(Entry.class)
                .list());
        return used.equals(entries)
                ? List.of()
                : List.of("Invariant 4: the door let in " + without(entries, used) + ", and the tickets say "
                        + without(used, entries));
    }

    private static List<Entry> without(Set<Entry> entries, Set<Entry> others) {
        return entries.stream().filter(entry -> !others.contains(entry)).toList();
    }
}
