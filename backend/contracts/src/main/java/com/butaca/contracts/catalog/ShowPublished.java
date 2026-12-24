package com.butaca.contracts.catalog;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.List;

/**
 * A show can be sold. It carries everything that Booking needs, because Booking cannot ask Catalog.
 *
 * <p>Each kind of section has its own list, so its type decides whether it has seats or a capacity.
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
        requireNonNull(headers);
        requireNonNull(showId);
        requireNonNull(title);
        requireNonNull(venue);
        requireNonNull(startsAt);
        requireNonNull(salesPolicy);
        numberedSections = List.copyOf(numberedSections);
        generalAdmissionSections = List.copyOf(generalAdmissionSections);
        if (numberedSections.isEmpty() && generalAdmissionSections.isEmpty()) {
            throw new IllegalArgumentException("A show needs sections");
        }
    }
}
