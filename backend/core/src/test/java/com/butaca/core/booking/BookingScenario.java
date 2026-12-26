package com.butaca.core.booking;

import com.butaca.core.booking.application.ChangeSalesPolicy;
import com.butaca.core.booking.application.CreateInventory;
import com.butaca.core.booking.application.Inventory.NewNumberedSection;
import com.butaca.core.booking.application.Inventory.NewSection;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.core.booking.domain.RequestedPlaces.Seats;
import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.core.booking.domain.Seat;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Prepares shows and holds, and reads the final state from the database. */
@TestComponent
public class BookingScenario {

    private final CreateInventory createInventory;
    private final ChangeSalesPolicy changeSalesPolicy;
    private final PlaceHold placeHold;
    private final JdbcClient jdbc;

    BookingScenario(
            CreateInventory createInventory,
            ChangeSalesPolicy changeSalesPolicy,
            PlaceHold placeHold,
            JdbcClient jdbc) {
        this.createInventory = createInventory;
        this.changeSalesPolicy = changeSalesPolicy;
        this.placeHold = placeHold;
        this.jdbc = jdbc;
    }

    public ShowInventory create(ShowBuilder show) {
        var inventory = show.build();
        createInventory.create(inventory);
        return inventory;
    }

    /** The next version of the policy, with the same opening. */
    public void changeLimit(ShowInventory show, int maxTicketsPerBuyer) {
        long version = jdbc.sql("SELECT version FROM booking.sales_policy WHERE show_id = ?")
                .param(show.id().value())
                .query(Long.class)
                .single();
        changeSalesPolicy.change(
                show.id(), new SalesPolicy(version + 1, show.salesPolicy().salesOpenAt(), maxTicketsPerBuyer));
    }

    /** From a new buyer. */
    public static PlaceHold.Request request(ShowInventory show, int quantity) {
        return request(new BuyerId(UUID.randomUUID()), show, quantity);
    }

    public static PlaceHold.Request request(BuyerId buyer, ShowInventory show, int quantity) {
        return new PlaceHold.Request(
                buyer, UUID.randomUUID(), show.id(), show.sections().getFirst().id(), new Quantity(quantity));
    }

    public static PlaceHold.Request requestSeats(ShowInventory show, Collection<SeatId> seats) {
        return requestSeats(new BuyerId(UUID.randomUUID()), show, seats);
    }

    /** In the section that has the seats. */
    public static PlaceHold.Request requestSeats(BuyerId buyer, ShowInventory show, Collection<SeatId> seats) {
        var section = show.sections().stream()
                .filter(candidate -> seatsOf(candidate).containsAll(seats))
                .findFirst()
                .orElseThrow();
        return new PlaceHold.Request(buyer, UUID.randomUUID(), show.id(), section.id(), new Seats(Set.copyOf(seats)));
    }

    /** Empty in general admission. */
    public static List<SeatId> seatsOf(NewSection section) {
        return section instanceof NewNumberedSection numbered
                ? numbered.seats().stream().map(Seat::id).toList()
                : List.of();
    }

    public HoldId hold(PlaceHold.Request request) {
        return ((Placed) placeHold.place(request)).reading().hold().id();
    }

    public void endTimeOf(HoldId hold) {
        jdbc.sql("UPDATE booking.seat_hold SET expires_at = now() - INTERVAL '1 second' WHERE id = ?")
                .param(hold.value())
                .update();
    }

    public void sell(SectionId section, int quantity) {
        jdbc.sql("UPDATE booking.section SET sold = ? WHERE id = ?")
                .params(quantity, section.value())
                .update();
    }

    public void startNow(ShowId show) {
        jdbc.sql("UPDATE booking.show SET starts_at = now() WHERE id = ?")
                .param(show.value())
                .update();
    }

    public record TakenSeat(UUID seatId, UUID holdId) {}

    /** What the inventory says. */
    public List<TakenSeat> takenSeats(SectionId section) {
        return jdbc.sql("SELECT id AS seat_id, hold_id FROM booking.seat WHERE section_id = ? AND hold_id IS NOT NULL")
                .param(section.value())
                .query(TakenSeat.class)
                .list();
    }

    /** What the holds say. It must match the inventory, and never repeat a seat. */
    public List<TakenSeat> seatsOfActiveHolds(SectionId section) {
        return jdbc.sql("""
                        SELECT s.seat_id, s.hold_id
                        FROM booking.held_seat s JOIN booking.seat_hold h ON h.id = s.hold_id
                        WHERE h.status = 'ACTIVE' AND h.section_id = ?
                        """).param(section.value()).query(TakenSeat.class).list();
    }

    public int held(SectionId section) {
        return jdbc.sql("SELECT held FROM booking.section WHERE id = ?")
                .param(section.value())
                .query(Integer.class)
                .single();
    }

    public int tickets(BuyerId buyer, ShowId show) {
        return jdbc.sql(
                        "SELECT coalesce(sum(tickets), 0) FROM booking.buyer_allowance WHERE buyer_id = ? AND show_id = ?")
                .params(buyer.value(), show.value())
                .query(Integer.class)
                .single();
    }

    public int ticketsOfActiveHolds(BuyerId buyer, ShowId show) {
        return jdbc.sql("""
                        SELECT coalesce(sum(h.quantity), 0)
                        FROM booking.seat_hold h JOIN booking.section s ON s.id = h.section_id
                        WHERE h.status = 'ACTIVE' AND h.buyer_id = ? AND s.show_id = ?
                        """)
                .params(buyer.value(), show.value())
                .query(Integer.class)
                .single();
    }

    public int placesOfActiveHolds(SectionId section) {
        return jdbc.sql(
                        "SELECT coalesce(sum(quantity), 0) FROM booking.seat_hold WHERE status = 'ACTIVE' AND section_id = ?")
                .param(section.value())
                .query(Integer.class)
                .single();
    }

    public int holdsWithStatus(SectionId section, String status) {
        return jdbc.sql("SELECT count(*) FROM booking.seat_hold WHERE section_id = ? AND status = ?")
                .params(section.value(), status)
                .query(Integer.class)
                .single();
    }
}
