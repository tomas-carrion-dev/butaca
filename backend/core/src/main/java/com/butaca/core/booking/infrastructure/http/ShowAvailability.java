package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.application.Inventory.AvailablePlaces;
import java.util.List;
import java.util.UUID;

record ShowAvailability(UUID showId, List<SectionAvailability> sections) {

    static ShowAvailability of(UUID showId, List<AvailablePlaces> sections) {
        return new ShowAvailability(
                showId,
                sections.stream()
                        .map(places -> new SectionAvailability(places.section().value(), places.available(), List.of()))
                        .toList());
    }

    /** @param unavailableSeatIds held or sold. Empty in a general admission section */
    record SectionAvailability(UUID sectionId, int available, List<UUID> unavailableSeatIds) {}
}
