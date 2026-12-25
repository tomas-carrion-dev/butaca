package com.butaca.core.catalog.application;

import com.butaca.shared.OrganizerId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saves a draft, which only its organizer can publish. */
@Service
public class CreateShow {

    private final Shows shows;

    CreateShow(Shows shows) {
        this.shows = shows;
    }

    @Transactional
    public Show create(OrganizerId organizer, NewShow show) {
        return shows.createDraft(organizer, show);
    }
}
