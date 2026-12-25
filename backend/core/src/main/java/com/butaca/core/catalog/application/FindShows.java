package com.butaca.core.catalog.application;

import com.butaca.core.catalog.application.Shows.Position;
import com.butaca.core.catalog.application.Shows.Search;
import com.butaca.shared.ShowId;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What anyone can see of the catalog: only the published shows. */
@Service
public class FindShows {

    private final Shows shows;

    FindShows(Shows shows) {
        this.shows = shows;
    }

    /** The ones that have not started, the next one first. */
    public Page list(Search search) {
        // One more than the page, to know if there is another one
        List<ShowSummary> found = shows.findUpcoming(new Search(search.text(), search.after(), search.limit() + 1));
        if (found.size() <= search.limit()) {
            return new Page(found, null);
        }
        List<ShowSummary> page = found.subList(0, search.limit());
        return new Page(
                page, new Position(page.getLast().startsAt(), page.getLast().id()));
    }

    /** Also when it has already started. Empty when it is a draft. */
    @Transactional(readOnly = true)
    public Optional<Show> find(ShowId id) {
        return shows.findPublished(id);
    }

    /** @param last the place of the last show of this page. Null if there are no more pages */
    public record Page(List<ShowSummary> shows, @Nullable Position last) {

        public Page {
            shows = List.copyOf(shows);
        }
    }
}
