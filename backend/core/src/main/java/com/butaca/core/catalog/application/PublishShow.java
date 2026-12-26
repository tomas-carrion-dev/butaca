package com.butaca.core.catalog.application;

import com.butaca.shared.OrganizerId;
import com.butaca.shared.ShowId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Makes a draft public and tells Booking to create its inventory. Repeating it does nothing. */
@Service
public class PublishShow {

    private final Shows shows;
    private final ShowMessages messages;

    PublishShow(Shows shows, ShowMessages messages) {
        this.shows = shows;
        this.messages = messages;
    }

    /** Returns whether the organizer has this show. */
    @Transactional
    public boolean publish(ShowId id, OrganizerId organizer) {
        // The lock makes a simultaneous request wait, and then find the show already published
        var show = shows.lock(id, organizer);
        if (show.isPresent() && !show.get().published()) {
            messages.published(shows.publish(id));
        }
        return show.isPresent();
    }
}
