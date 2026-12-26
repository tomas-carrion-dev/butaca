package com.butaca.core.catalog.application;

import com.butaca.shared.OrganizerId;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fills an empty catalog, to try the application. */
@Service
public class LoadSampleShows {

    private final Shows shows;
    private final CreateShow createShow;
    private final PublishShow publishShow;

    LoadSampleShows(Shows shows, CreateShow createShow, PublishShow publishShow) {
        this.shows = shows;
        this.createShow = createShow;
        this.publishShow = publishShow;
    }

    /** All or none: with some of them saved, the next start would not create the rest. */
    @Transactional
    public void load(OrganizerId organizer, List<NewShow> samples) {
        if (!shows.isEmpty()) {
            return;
        }
        for (NewShow sample : samples) {
            publishShow.publish(createShow.create(organizer, sample).id(), organizer);
        }
    }
}
