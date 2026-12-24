package com.butaca.core.booking.infrastructure.http;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Only the contract. S1-10 implements it. */
@RestController
class AvailabilityController {

    @GetMapping("/api/v1/shows/{showId}/availability")
    ShowAvailability getAvailability(@PathVariable UUID showId) {
        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED);
    }
}
