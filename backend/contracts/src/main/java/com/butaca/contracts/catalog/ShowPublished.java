package com.butaca.contracts.catalog;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.List;

/**
 * A show can be sold. It carries everything that Booking needs, because Booking cannot ask Catalog.
 *
 * <p>The two kinds of section are separate lists, so a section never has seats and a capacity at the
 * same time.
 */
public record ShowPublished(
        MessageHeaders headers,
        ShowId showId,
        String title,
        String venue,
        Instant startsAt,
        SalesPolicy salesPolicy,
        List<NumberedSection> numberedSections,
        List<GeneralAdmissionSection> generalAdmissionSections) {

    public ShowPublished {
        numberedSections = List.copyOf(numberedSections);
        generalAdmissionSections = List.copyOf(generalAdmissionSections);
        if (numberedSections.isEmpty() && generalAdmissionSections.isEmpty()) {
            throw new IllegalArgumentException("A show needs sections");
        }
    }
}
