package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.infrastructure.http.BookingProblems.HoldExpiredProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.HoldNotActiveProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.IdempotencyKeyReusedProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.RequestInProgressProblem;
import com.butaca.shared.BuyerId;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Only the contract. S1-14 implements it. */
@RestController
@RequestMapping("/api/v1/orders")
class OrderController {

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @ApiResponse(
            responseCode = "202",
            description = "The payment is in progress",
            useReturnTypeSchema = true,
            headers =
                    @Header(
                            name = HttpHeaders.LOCATION,
                            description = "Where to ask for the status of the order",
                            required = true,
                            schema = @Schema(type = "string", format = "uri-reference")))
    @ApiResponse(
            responseCode = "409",
            description = "The hold cannot be paid now",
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
                                                HoldExpiredProblem.class,
                                                HoldNotActiveProblem.class,
                                                RequestInProgressProblem.class
                                            })))
    @ApiResponse(
            responseCode = "422",
            description = "The request breaks a rule",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = IdempotencyKeyReusedProblem.class)))
    OrderDetails startOrder(
            BuyerId buyer,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody StartOrderRequest request) {
        throw notImplemented();
    }

    @GetMapping("/{orderId}")
    OrderDetails getOrder(BuyerId buyer, @PathVariable UUID orderId) {
        throw notImplemented();
    }

    @GetMapping
    OrderPage listOrders(
            BuyerId buyer,
            @RequestParam(required = false) @Size(max = 200) @Nullable String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        throw notImplemented();
    }

    private static ResponseStatusException notImplemented() {
        return new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED);
    }
}
