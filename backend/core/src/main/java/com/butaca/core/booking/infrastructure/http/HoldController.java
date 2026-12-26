package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.application.BuyerAllowances.Allowance;
import com.butaca.core.booking.application.FindHold;
import com.butaca.core.booking.application.HoldReading;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.PlaceHoldResult.KeyReused;
import com.butaca.core.booking.application.PlaceHoldResult.NotEnoughStock;
import com.butaca.core.booking.application.PlaceHoldResult.NotOnSaleYet;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.application.PlaceHoldResult.PurchaseLimitExceeded;
import com.butaca.core.booking.application.PlaceHoldResult.QuantityInNumberedSection;
import com.butaca.core.booking.application.PlaceHoldResult.RequestInProgress;
import com.butaca.core.booking.application.PlaceHoldResult.SalesClosed;
import com.butaca.core.booking.application.PlaceHoldResult.SeatsInGeneralAdmission;
import com.butaca.core.booking.application.PlaceHoldResult.SeatsUnavailable;
import com.butaca.core.booking.application.PlaceHoldResult.UnknownSeats;
import com.butaca.core.booking.application.PlaceHoldResult.UnknownSection;
import com.butaca.core.booking.application.ReleaseHold;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.infrastructure.http.BookingProblems.BookingProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.HoldNotActiveProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.IdempotencyKeyReusedProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.InvalidFieldProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.NotEnoughStockProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.PurchaseLimitExceededProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.RequestInProgressProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.SalesClosedProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.SeatsUnavailableProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.ShowNotOnSaleProblem;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/holds")
class HoldController {

    private final PlaceHold placeHold;
    private final FindHold findHold;
    private final ReleaseHold releaseHold;

    HoldController(PlaceHold placeHold, FindHold findHold, ReleaseHold releaseHold) {
        this.placeHold = placeHold;
        this.findHold = findHold;
        this.releaseHold = releaseHold;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponse(responseCode = "201", description = "The places are held", useReturnTypeSchema = true)
    @ApiResponse(
            responseCode = "409",
            description = "The places cannot be held now",
            headers =
                    @Header(
                            name = HttpHeaders.RETRY_AFTER,
                            description = "Seconds to wait. Only when the request is in progress",
                            schema = @Schema(type = "integer")),
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema =
                                    @Schema(
                                            oneOf = {
                                                NotEnoughStockProblem.class,
                                                SeatsUnavailableProblem.class,
                                                ShowNotOnSaleProblem.class,
                                                SalesClosedProblem.class,
                                                RequestInProgressProblem.class
                                            })))
    @ApiResponse(
            responseCode = "422",
            description = "The request breaks a rule",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema =
                                    @Schema(
                                            oneOf = {
                                                PurchaseLimitExceededProblem.class,
                                                IdempotencyKeyReusedProblem.class
                                            })))
    HoldDetails placeHold(
            BuyerId buyer,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody PlaceHoldRequest request) {
        var result = placeHold.place(new PlaceHold.Request(
                buyer,
                idempotencyKey,
                new ShowId(request.showId()),
                new SectionId(request.sectionId()),
                request.places()));
        return switch (result) {
            case Placed(HoldReading reading) -> HoldDetails.of(reading);
            case UnknownSection() -> throw notFound();
            case QuantityInNumberedSection() ->
                throw problem(new InvalidFieldProblem("quantity", "the section is numbered: choose its seats"));
            case SeatsInGeneralAdmission() ->
                throw problem(new InvalidFieldProblem("seatIds", "the section has no numbered seats"));
            case UnknownSeats() ->
                throw problem(new InvalidFieldProblem("seatIds", "a seat does not belong to the section"));
            case SeatsUnavailable(List<SeatId> taken) ->
                throw problem(new SeatsUnavailableProblem(
                        taken.stream().map(SeatId::value).toList()));
            case NotOnSaleYet(Instant salesOpenAt) -> throw problem(new ShowNotOnSaleProblem(salesOpenAt));
            case SalesClosed() -> throw problem(new SalesClosedProblem());
            case PurchaseLimitExceeded(Allowance(int maxTicketsPerBuyer, int remaining)) ->
                throw problem(new PurchaseLimitExceededProblem(maxTicketsPerBuyer, remaining));
            case NotEnoughStock() -> throw problem(new NotEnoughStockProblem());
            case KeyReused() -> throw problem(new IdempotencyKeyReusedProblem());
            case RequestInProgress() -> throw problem(new RequestInProgressProblem());
        };
    }

    @GetMapping("/{holdId}")
    HoldDetails getHold(BuyerId buyer, @PathVariable UUID holdId) {
        return findHold.find(new HoldId(holdId), buyer).map(HoldDetails::of).orElseThrow(HoldController::notFound);
    }

    @DeleteMapping("/{holdId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "204", description = "The hold is released")
    @ApiResponse(
            responseCode = "409",
            description = "The hold is being paid or already sold",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = HoldNotActiveProblem.class)))
    void releaseHold(BuyerId buyer, @PathVariable UUID holdId) {
        switch (releaseHold.release(new HoldId(holdId), buyer)) {
            case RELEASED -> {}
            case IN_AN_ORDER -> throw problem(new HoldNotActiveProblem());
            case UNKNOWN -> throw notFound();
        }
    }

    private static BookingProblemException problem(BookingProblem problem) {
        return new BookingProblemException(problem);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
