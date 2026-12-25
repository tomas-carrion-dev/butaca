package com.butaca.core.ticketing.infrastructure.http;

import com.butaca.core.ticketing.application.CheckInResult.Accepted;
import com.butaca.core.ticketing.application.CheckInResult.AlreadyUsed;
import com.butaca.core.ticketing.application.CheckInResult.AnotherShow;
import com.butaca.core.ticketing.application.CheckInResult.InvalidCredential;
import com.butaca.core.ticketing.application.CheckInTicket;
import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.CredentialInvalidProblem;
import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.TicketAlreadyUsedProblem;
import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.WrongShowProblem;
import com.butaca.shared.ShowId;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CheckInController {

    private final CheckInTicket checkInTicket;

    CheckInController(CheckInTicket checkInTicket) {
        this.checkInTicket = checkInTicket;
    }

    @PostMapping("/api/v1/check-ins")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponse(responseCode = "201", description = "The person can enter", useReturnTypeSchema = true)
    @ApiResponse(
            responseCode = "409",
            description = "Someone already entered with this ticket",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = TicketAlreadyUsedProblem.class)))
    @ApiResponse(
            responseCode = "422",
            description = "The code does not let anyone enter this show",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(oneOf = {CredentialInvalidProblem.class, WrongShowProblem.class})))
    CheckInDetails checkIn(@Valid @RequestBody CheckInRequest request) {
        var result = checkInTicket.checkIn(request.credential(), new ShowId(request.showId()), request.deviceId());
        return switch (result) {
            case Accepted accepted -> CheckInDetails.of(accepted);
            case InvalidCredential() -> throw new TicketingProblemException(new CredentialInvalidProblem());
            case AnotherShow() -> throw new TicketingProblemException(new WrongShowProblem());
            case AlreadyUsed(Instant firstCheckInAt, boolean sameDevice) ->
                throw new TicketingProblemException(new TicketAlreadyUsedProblem(firstCheckInAt, sameDevice));
        };
    }
}
