package com.butaca.core.ticketing.application;

import com.butaca.core.ticketing.application.CheckInResult.Accepted;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Port: the saved tickets. */
public interface Tickets {

    /** Skips the tickets that already exist and the seats that already have one. Returns how many it saved. */
    int issue(ConfirmedOrder order);

    int countOf(OrderId order);

    void deleteAllOf(OrderId order);

    /**
     * Newest first.
     *
     * @param after the last ticket of the page before. Null for the first page
     */
    List<Ticket> findOf(BuyerId buyer, @Nullable TicketId after, int limit);

    /** Empty also when the ticket belongs to another buyer. */
    Optional<TicketCredential> findCredential(TicketId id, BuyerId buyer);

    /** Empty if the ticket is not valid for this show with this credential. */
    Optional<Accepted> checkIn(TicketCredential credential, ShowId show, UUID device);

    /** Empty if no ticket has this credential. */
    Optional<Usage> findUsage(TicketCredential credential);

    /** @param firstCheckIn null if nobody has entered */
    record Usage(ShowId show, @Nullable CheckIn firstCheckIn) {}

    record CheckIn(Instant at, UUID device) {}
}
