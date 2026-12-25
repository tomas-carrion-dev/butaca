package com.butaca.core.catalog.infrastructure.http;

import com.butaca.core.catalog.application.CreateShow;
import com.butaca.core.catalog.application.FindShows;
import com.butaca.core.catalog.application.PublishShow;
import com.butaca.core.catalog.application.SetSalesPolicy;
import com.butaca.core.catalog.application.Shows.Position;
import com.butaca.core.catalog.application.Shows.Search;
import com.butaca.shared.OrganizerId;
import com.butaca.shared.ShowId;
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

@RestController
@RequestMapping("/api/v1/shows")
class ShowController {

    private final FindShows findShows;
    private final CreateShow createShow;
    private final SetSalesPolicy setSalesPolicy;
    private final PublishShow publishShow;

    ShowController(FindShows findShows, CreateShow createShow, SetSalesPolicy setSalesPolicy, PublishShow publishShow) {
        this.findShows = findShows;
        this.createShow = createShow;
        this.setSalesPolicy = setSalesPolicy;
        this.publishShow = publishShow;
    }

    @GetMapping
    ShowPage listShows(
            @RequestParam(required = false) @Size(max = 100) @Nullable String search,
            @RequestParam(required = false) @Size(max = 200) @Nullable String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return ShowPage.of(findShows.list(new Search(search, cursor == null ? null : positionOf(cursor), limit)));
    }

    @GetMapping("/{showId}")
    ShowDetails getShow(@PathVariable UUID showId) {
        return findShows.find(new ShowId(showId)).map(ShowDetails::of).orElseThrow(ShowController::notFound);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ShowDetails createShow(OrganizerId organizer, @Valid @RequestBody CreateShowRequest request) {
        return ShowDetails.of(createShow.create(organizer, request.toNewShow()));
    }

    @PutMapping("/{showId}/sales-policy")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeSalesPolicy(
            OrganizerId organizer, @PathVariable UUID showId, @Valid @RequestBody SalesPolicyRequest request) {
        var result =
                setSalesPolicy.set(new ShowId(showId), organizer, request.salesOpenAt(), request.maxTicketsPerBuyer());
        switch (result) {
            case ACCEPTED -> {}
            case SHOW_NOT_FOUND -> throw notFound();
            case OPENS_TOO_LATE ->
                throw new InvalidShowValueException("salesOpenAt", SalesPolicyRequest.OPENS_TOO_LATE);
        }
    }

    @PostMapping("/{showId}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publishShow(OrganizerId organizer, @PathVariable UUID showId) {
        if (!publishShow.publish(new ShowId(showId), organizer)) {
            throw notFound();
        }
    }

    private static Position positionOf(String cursor) {
        return ShowCursor.read(cursor)
                .orElseThrow(() -> new InvalidShowValueException("cursor", "is not the cursor of a page"));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
