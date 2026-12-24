package com.butaca.core.catalog.infrastructure.http;

import com.butaca.shared.OrganizerId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Only the contract. S1-07 implements it. */
@RestController
@RequestMapping("/api/v1/shows")
class ShowController {

    @GetMapping
    ShowPage listShows(
            @RequestParam(required = false) @Size(max = 100) @Nullable String search,
            @RequestParam(required = false) @Size(max = 200) @Nullable String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        throw notImplemented();
    }

    @GetMapping("/{showId}")
    ShowDetails getShow(@PathVariable UUID showId) {
        throw notImplemented();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ShowDetails createShow(OrganizerId organizer, @Valid @RequestBody CreateShowRequest request) {
        throw notImplemented();
    }

    @PutMapping("/{showId}/sales-policy")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeSalesPolicy(
            OrganizerId organizer, @PathVariable UUID showId, @Valid @RequestBody SalesPolicyRequest request) {
        throw notImplemented();
    }

    @PostMapping("/{showId}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publishShow(OrganizerId organizer, @PathVariable UUID showId) {
        throw notImplemented();
    }

    private static ResponseStatusException notImplemented() {
        return new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED);
    }
}
