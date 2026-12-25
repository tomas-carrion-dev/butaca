package com.butaca.core.booking.application;

import com.butaca.shared.BuyerId;
import com.butaca.shared.ShowId;
import java.util.Optional;

/** Port: the tickets that each buyer has of each show, compared with the limit of the show. */
public interface BuyerAllowances {

    /** False, without any change, if the buyer would have more tickets than the limit. */
    boolean take(BuyerId buyer, ShowId show, int quantity);

    void giveBack(BuyerId buyer, ShowId show, int quantity);

    /** Empty if the show is unknown. */
    Optional<Allowance> find(BuyerId buyer, ShowId show);

    /** @param remaining zero also when the limit is now lower than what the buyer has */
    record Allowance(int maxTicketsPerBuyer, int remaining) {}
}
