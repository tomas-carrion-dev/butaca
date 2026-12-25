package com.butaca.core.booking;

import com.butaca.core.booking.application.CreateInventory;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Prepares shows and holds, and reads the final state from the database. */
@TestComponent
public class BookingScenario {

    private final CreateInventory createInventory;
    private final PlaceHold placeHold;
    private final JdbcClient jdbc;

    BookingScenario(CreateInventory createInventory, PlaceHold placeHold, JdbcClient jdbc) {
        this.createInventory = createInventory;
        this.placeHold = placeHold;
        this.jdbc = jdbc;
    }

    public ShowInventory create(ShowBuilder show) {
        var inventory = show.build();
        createInventory.create(inventory);
        return inventory;
    }

    public static PlaceHold.Request request(ShowInventory show, int quantity) {
        return new PlaceHold.Request(
                new BuyerId(UUID.randomUUID()),
                UUID.randomUUID(),
                show.id(),
                show.sections().getFirst().id(),
                new Quantity(quantity));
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

    public int held(SectionId section) {
        return jdbc.sql("SELECT held FROM booking.section WHERE id = ?")
                .param(section.value())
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
