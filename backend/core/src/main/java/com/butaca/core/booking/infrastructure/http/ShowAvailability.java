package com.butaca.core.booking.infrastructure.http;

import java.util.List;
import java.util.UUID;

record ShowAvailability(UUID showId, List<SectionAvailability> sections) {

    /** @param unavailableSeatIds held or sold. Empty in a general admission section */
    record SectionAvailability(UUID sectionId, int available, List<UUID> unavailableSeatIds) {}
}
