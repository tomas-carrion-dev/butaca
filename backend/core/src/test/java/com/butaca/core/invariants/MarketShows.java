package com.butaca.core.invariants;

import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.TICKETING;
import static com.butaca.core.ticketing.OrderBuilder.anOrder;

import com.butaca.core.booking.BookingScenario;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The shows of a run, with few places and a low limit, so that most of the buyers lose. */
final class MarketShows {

    /** The show whose orders may wait for a person for ever, because the provider refuses to end them. */
    static final int DISPUTES = 0;

    static final int SEATS = 40;
    static final int IMPOSSIBLE_SEATS = 8;
    static final int LARGEST_LIMIT = 6;

    private static final int PLACES_WITHOUT_SEAT = 40;
    private static final int FIRST_LIMIT = 4;

    private final RunningButaca butaca;
    private final List<ShowInventory> shows = new ArrayList<>();
    private final Map<ShowId, Integer> highestLimits = new HashMap<>();
    /** The ones that have the tickets of the impossible seats. */
    private final Map<ShowId, OrderId> inventedOrders = new HashMap<>();

    MarketShows(RunningButaca butaca, int onSale) {
        this.butaca = butaca;
        for (int show = 0; show <= onSale; show++) {
            var created = butaca.call(
                    BOOKING,
                    application -> application
                            .getBean(BookingScenario.class)
                            .create(aShow().generalAdmission(PLACES_WITHOUT_SEAT)
                                    .numbered(SEATS)
                                    .maxTicketsPerBuyer(FIRST_LIMIT)));
            var invented = butaca.call(
                    TICKETING,
                    application -> application
                            .getBean(TicketingScenario.class)
                            .issue(anOrder()
                                    .show(created.id())
                                    .seats(seatsOf(created.sections().getLast()).subList(0, IMPOSSIBLE_SEATS))));
            shows.add(created);
            inventedOrders.put(created.id(), invented.id());
            highestLimits.put(created.id(), FIRST_LIMIT);
        }
    }

    ShowInventory get(int show) {
        return shows.get(show);
    }

    /** Every one except {@link #DISPUTES}. */
    List<ShowId> onSale() {
        return shows.stream().skip(1).map(ShowInventory::id).toList();
    }

    /** One change at a time, because two at once would save the same version. */
    synchronized void changeLimit(ShowInventory show, int limit) {
        highestLimits.merge(show.id(), limit, Math::max);
        butaca.call(BOOKING, application -> {
            application.getBean(BookingScenario.class).changeLimit(show, limit);
            return limit;
        });
    }

    /** While it checks, no limit changes: a buyer could already use one that the check does not know. */
    synchronized <T> T check(List<ShowId> which, Function<List<CheckedShow>, T> check) {
        return check.apply(which.stream()
                .map(id -> new CheckedShow(id, highestLimits.get(id)).withInventedOrder(inventedOrders.get(id)))
                .toList());
    }

    List<ShowId> all() {
        return shows.stream().map(ShowInventory::id).toList();
    }
}
