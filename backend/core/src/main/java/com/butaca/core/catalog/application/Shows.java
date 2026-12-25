package com.butaca.core.catalog.application;

import com.butaca.shared.OrganizerId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** Port: the saved shows. */
public interface Shows {

    Show createDraft(OrganizerId organizer, NewShow show);

    /**
     * Nobody else can change the show until the transaction ends. Empty also when it belongs to
     * another organizer.
     */
    Optional<LockedShow> lock(ShowId id, OrganizerId organizer);

    /** The show must be locked. */
    Show publish(ShowId id);

    /** The show must be locked. */
    void changePolicy(ShowId id, SalesPolicy policy);

    /** Empty also when the show is a draft. */
    Optional<Show> findPublished(ShowId id);

    /** The published shows that have not started, the next one first. */
    List<ShowSummary> findUpcoming(Search search);

    boolean isEmpty();

    /** What a change of a show needs to know about it. */
    record LockedShow(Instant startsAt, SalesPolicy salesPolicy, boolean published) {}

    /**
     * @param text in the title or the venue, without telling apart capitals or accents. Null for all
     * @param after the last show of the page before. Null for the first page
     */
    record Search(@Nullable String text, @Nullable Position after, int limit) {}

    /** The place of a show in the list. Several can start at the same time. */
    record Position(Instant startsAt, ShowId id) {}
}
