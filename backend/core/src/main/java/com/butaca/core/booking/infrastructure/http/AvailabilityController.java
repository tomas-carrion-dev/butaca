package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.application.FindAvailability;
import com.butaca.shared.ShowId;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AvailabilityController {

    private final FindAvailability findAvailability;

    AvailabilityController(FindAvailability findAvailability) {
        this.findAvailability = findAvailability;
    }

    @GetMapping("/api/v1/shows/{showId}/availability")
    ShowAvailability getAvailability(@PathVariable UUID showId) {
        var sections = findAvailability.find(new ShowId(showId));
        if (sections.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ShowAvailability.of(showId, sections);
    }
}
