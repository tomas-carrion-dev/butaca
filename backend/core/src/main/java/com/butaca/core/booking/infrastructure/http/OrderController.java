package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.application.FindOrder;
import com.butaca.core.booking.application.ListOrders;
import com.butaca.core.booking.application.StartOrder;
import com.butaca.core.booking.application.StartOrderResult.HoldExpired;
import com.butaca.core.booking.application.StartOrderResult.HoldNotActive;
import com.butaca.core.booking.application.StartOrderResult.KeyReused;
import com.butaca.core.booking.application.StartOrderResult.RequestInProgress;
import com.butaca.core.booking.application.StartOrderResult.Started;
import com.butaca.core.booking.application.StartOrderResult.UnknownHold;
import com.butaca.core.booking.application.StartOrderResult.WrongNumberOfAttendees;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.infrastructure.http.BookingProblems.BookingProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.HoldExpiredProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.HoldNotActiveProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.IdempotencyKeyReusedProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.InvalidFieldProblem;
import com.butaca.core.booking.infrastructure.http.BookingProblems.RequestInProgressProblem;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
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

@RestController
@RequestMapping("/api/v1/orders")
class OrderController {

    private final StartOrder startOrder;
    private final FindOrder findOrder;
    private final ListOrders listOrders;

    OrderController(StartOrder startOrder, FindOrder findOrder, ListOrders listOrders) {
        this.startOrder = startOrder;
        this.findOrder = findOrder;
        this.listOrders = listOrders;
    }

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
            @Valid @RequestBody StartOrderRequest request,
            HttpServletResponse response) {
        var result = startOrder.start(new StartOrder.Request(
                buyer, idempotencyKey, new HoldId(request.holdId()), request.names(), request.paymentToken()));
        return switch (result) {
            case Started(var order) -> {
                response.setHeader(
                        HttpHeaders.LOCATION, "/api/v1/orders/" + order.id().value());
                yield OrderDetails.of(order);
            }
            case UnknownHold() -> throw notFound();
            case HoldExpired() -> throw problem(new HoldExpiredProblem());
            case HoldNotActive() -> throw problem(new HoldNotActiveProblem());
            case WrongNumberOfAttendees(int places) ->
                throw problem(new InvalidFieldProblem("attendees", "must be " + places + ", one for each place"));
            case KeyReused() -> throw problem(new IdempotencyKeyReusedProblem());
            case RequestInProgress() -> throw problem(new RequestInProgressProblem());
        };
    }

    @GetMapping("/{orderId}")
    OrderDetails getOrder(BuyerId buyer, @PathVariable UUID orderId) {
        return findOrder.find(new OrderId(orderId), buyer).map(OrderDetails::of).orElseThrow(OrderController::notFound);
    }

    @GetMapping
    OrderPage listOrders(
            BuyerId buyer,
            @RequestParam(required = false) @Size(max = 200) @Nullable String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return OrderPage.of(listOrders.list(buyer, cursor == null ? null : orderOf(cursor), limit));
    }

    /** The cursor is the last order of the page before. */
    private static OrderId orderOf(String cursor) {
        try {
            var id = UUID.fromString(cursor);
            // Java also reads incomplete ids, such as 1-1-1-1-1
            if (id.toString().equalsIgnoreCase(cursor)) {
                return new OrderId(id);
            }
        } catch (IllegalArgumentException _) {
            // The answer is the same as for an incomplete id
        }
        throw problem(new InvalidFieldProblem("cursor", "is not the cursor of a page"));
    }

    private static BookingProblemException problem(BookingProblem problem) {
        return new BookingProblemException(problem);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
