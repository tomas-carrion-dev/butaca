package com.butaca.core.catalog.application;

import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.List;

/** A show with everything that can be sold, in the order that its organizer chose. */
public record Show(
        ShowId id, String title, String venue, Instant startsAt, SalesPolicy salesPolicy, List<Section> sections) {

    public Show {
        sections = List.copyOf(sections);
    }
}
