package com.butaca.core.ticketing.infrastructure.http;

import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.CredentialInvalidProblem;
import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.TicketAlreadyUsedProblem;
import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.WrongShowProblem;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Only the contract. S1-15 implements it, and S1-09 lets only gate staff use it. */
@RestController
class CheckInController {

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
        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED);
    }
}
