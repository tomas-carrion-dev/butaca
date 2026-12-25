package com.butaca.core.catalog.application;

import com.butaca.core.catalog.application.Shows.LockedShow;
import com.butaca.shared.OrganizerId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Changes the selling rules of a show. */
@Service
public class SetSalesPolicy {

    private final Shows shows;
    private final ShowMessages messages;

    SetSalesPolicy(Shows shows, ShowMessages messages) {
        this.shows = shows;
        this.messages = messages;
    }

    @Transactional
    public Result set(ShowId id, OrganizerId organizer, Instant salesOpenAt, int maxTicketsPerBuyer) {
        var show = shows.lock(id, organizer);
        if (show.isEmpty()) {
            return Result.SHOW_NOT_FOUND;
        }
        if (!salesOpenAt.isBefore(show.get().startsAt())) {
            return Result.OPENS_TOO_LATE;
        }
        save(id, show.get(), show.get().salesPolicy().changedTo(salesOpenAt, maxTicketsPerBuyer));
        return Result.ACCEPTED;
    }

    private void save(ShowId id, LockedShow show, SalesPolicy policy) {
        if (policy.equals(show.salesPolicy())) {
            return;
        }
        shows.changePolicy(id, policy);
        // The policy of a draft goes in the message that publishes it
        if (show.published()) {
            messages.policyChanged(id, policy);
        }
    }

    public enum Result {
        ACCEPTED,
        SHOW_NOT_FOUND,
        /** The sale would not open before the show starts. */
        OPENS_TOO_LATE
    }
}
