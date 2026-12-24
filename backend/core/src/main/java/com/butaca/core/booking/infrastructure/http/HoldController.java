package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.infrastructure.http.BookingProblems.HoldNotActiveProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.IdempotencyKeyReusedProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.NotEnoughStockProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.PurchaseLimitExceededProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.RequestInProgressProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.SalesClosedProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.SeatsUnavailableProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.ShowNotOnSaleProblem;
import com.butaca.shared.BuyerId;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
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

/** Only the contract. S1-10, S1-11 and S1-12 implement it. */
@RestController
@RequestMapping("/api/v1/holds")
class HoldController {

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
        throw notImplemented();
    }

    @GetMapping("/{holdId}")
    HoldDetails getHold(BuyerId buyer, @PathVariable UUID holdId) {
        throw notImplemented();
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
        throw notImplemented();
    }

    private static ResponseStatusException notImplemented() {
        return new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED);
    }
}
