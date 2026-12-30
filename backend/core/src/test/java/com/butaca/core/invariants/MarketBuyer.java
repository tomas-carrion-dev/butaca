package com.butaca.core.invariants;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.programs.ButacaModule.BOOKING;

import com.butaca.core.booking.BookingScenario;
import com.butaca.core.booking.Race;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult;
import com.butaca.core.booking.application.PlaceHoldResult.NotEnoughStock;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.application.PlaceHoldResult.PurchaseLimitExceeded;
import com.butaca.core.booking.application.PlaceHoldResult.SeatsUnavailable;
import com.butaca.core.booking.application.ReleaseHold;
import com.butaca.core.booking.application.StartOrder;
import com.butaca.core.booking.application.StartOrderResult;
import com.butaca.core.booking.application.StartOrderResult.Started;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.invariants.Door.Paid;
import com.butaca.core.invariants.Visit.Ending;
import com.butaca.core.invariants.Visit.Places;
import com.butaca.core.invariants.Visit.Rival;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Does the visits of a list, one after another, and checks each answer. */
final class MarketBuyer {

    private static final int REPETITIONS = 3;

    private final RunningButaca butaca;
    private final MarketShows shows;
    private final Door door;
    private final JdbcClient jdbc;
    private final List<OrderId> orders = new ArrayList<>();
    private BuyerId account = new BuyerId(UUID.randomUUID());

    MarketBuyer(RunningButaca butaca, MarketShows shows, Door door, ModuleDatabases databases) {
        this.butaca = butaca;
        this.shows = shows;
        this.door = door;
        this.jdbc = databases.of(BOOKING);
    }

    /** The ones that the buyer knows about. */
    List<OrderId> orders() {
        return orders;
    }

    void visit(Visit visit) throws Exception {
        if (visit.newBuyer()) {
            account = new BuyerId(UUID.randomUUID());
        }
        var show = shows.get(visit.show());
        visit.newLimit().ifPresent(limit -> shows.changeLimit(show, limit));
        var request = switch (visit.places()) {
            case Places.GeneralAdmission(int quantity) -> request(account, show, quantity);
            case Places.Numbered(var positions) -> {
                var seats = seatsOf(show.sections().getLast());
                yield requestSeats(
                        account, show, positions.stream().map(seats::get).toList());
            }
        };
        var held = hold(request, visit.repeatsTheHold());
        if (held.isPresent()) {
            end(visit.ending(), held.get(), request);
        }
    }

    /** Empty if there is no place for this buyer. */
    private Optional<HoldId> hold(PlaceHold.Request request, boolean repeated) throws Exception {
        var results = Race.run(repeated ? REPETITIONS : 1, () -> untilAnswered(request));
        var holds = results.stream()
                .filter(Placed.class::isInstance)
                .map(placed -> ((Placed) placed).reading().hold().id())
                .distinct()
                .toList();
        boolean allExpected = results.stream()
                .allMatch(result -> result instanceof Placed
                        || result instanceof NotEnoughStock
                        || result instanceof SeatsUnavailable
                        || result instanceof PurchaseLimitExceeded);
        if (holds.size() > 1 || !allExpected) {
            throw new IllegalStateException("One key to hold places got " + results);
        }
        return holds.stream().findFirst();
    }

    private PlaceHoldResult untilAnswered(PlaceHold.Request request) {
        PlaceHoldResult result;
        do {
            result = butaca.call(
                    BOOKING, application -> application.getBean(PlaceHold.class).place(request));
        } while (result instanceof PlaceHoldResult.RequestInProgress);
        return result;
    }

    private void end(Ending ending, HoldId hold, PlaceHold.Request request) throws Exception {
        switch (ending) {
            case Ending.Release() -> release(hold);
            case Ending.LetExpire() -> endTimeOf(hold);
            case Ending.Pay pay -> pay(pay, hold, request);
        }
    }

    private boolean release(HoldId hold) {
        return butaca.call(
                        BOOKING,
                        application -> application.getBean(ReleaseHold.class).release(hold, account))
                == ReleaseHold.Outcome.RELEASED;
    }

    private boolean endTimeOf(HoldId hold) {
        butaca.call(BOOKING, application -> {
            application.getBean(BookingScenario.class).endTimeOf(hold);
            return hold;
        });
        return true;
    }

    private void pay(Ending.Pay pay, HoldId hold, PlaceHold.Request request) throws Exception {
        var names = Collections.nCopies(request.places().quantity(), "Example Person");
        var payment = new StartOrder.Request(account, UUID.randomUUID(), hold, names, pay.token());
        List<Callable<Object>> tasks =
                new ArrayList<>(Collections.nCopies(pay.repeated() ? REPETITIONS : 1, () -> untilAnswered(payment)));
        if (pay.repeated()) {
            var another = new StartOrder.Request(account, UUID.randomUUID(), hold, names, pay.token());
            tasks.add(() -> untilAnswered(another));
        }
        switch (pay.rival()) {
            case NONE -> {}
            case EXPIRY -> tasks.add(() -> endTimeOf(hold));
            case RELEASE -> tasks.add(() -> release(hold));
        }
        var started = orderIn(Race.run(tasks), pay.rival(), hold);
        started.ifPresent(order -> {
            orders.add(order);
            pay.deadlineInMilliseconds().ifPresent(time -> endDeadline(order, time));
            if (pay.enters()) {
                door.waitForTickets(new Paid(order, account, request.show()));
            }
        });
    }

    private StartOrderResult untilAnswered(StartOrder.Request payment) {
        StartOrderResult result;
        do {
            result = butaca.call(
                    BOOKING,
                    application -> application.getBean(StartOrder.class).start(payment));
        } while (result instanceof StartOrderResult.RequestInProgress);
        return result;
    }

    /** One order at most. None only if something else ended the hold, and then never both. */
    private Optional<OrderId> orderIn(List<Object> results, Rival rival, HoldId hold) {
        var started = results.stream()
                .filter(Started.class::isInstance)
                .map(result -> ((Started) result).order().id())
                .distinct()
                .toList();
        boolean released = rival == Rival.RELEASE && results.getLast().equals(true) && !releasedByItsOrder(hold);
        boolean right = switch (rival) {
            case NONE -> started.size() == 1;
            case EXPIRY -> started.size() <= 1;
            case RELEASE -> started.size() == (released ? 0 : 1);
        };
        if (!right) {
            throw new IllegalStateException(
                    "One hold got " + started.size() + " orders against " + rival + ": " + results);
        }
        return started.stream().findFirst();
    }

    /** A late release gets the same answer when the order already returned the places. */
    private boolean releasedByItsOrder(HoldId hold) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT FROM booking.order_process
                                       WHERE hold_id = ? AND status IN ('CANCELLED', 'REFUNDED'))
                        """).param(hold.value()).query(Boolean.class).single();
    }

    /** Often just when the authorization arrives. */
    private void endDeadline(OrderId order, int milliseconds) {
        jdbc.sql("""
                        UPDATE booking.order_process
                        SET deadline_at = clock_timestamp() + ? * INTERVAL '1 millisecond'
                        WHERE id = ?
                        """).params(milliseconds, order.value()).update();
    }
}
