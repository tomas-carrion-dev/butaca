package com.butaca.core.ticketing.infrastructure.http;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** The errors of Ticketing that a client can act on, told apart by their type. */
final class TicketingProblems {

    private TicketingProblems() {}

    /** @param sameDevice this device made the first check-in, so it is probably a repeated scan */
    record TicketAlreadyUsedProblem(
            @Schema(allowableValues = TYPE) String type,
            String title,
            int status,
            Instant firstCheckInAt,
            boolean sameDevice) {

        static final String TYPE = "/problems/ticket-already-used";

        TicketAlreadyUsedProblem(Instant firstCheckInAt, boolean sameDevice) {
            this(TYPE, "The ticket was already used", 409, firstCheckInAt, sameDevice);
        }
    }

    record CredentialInvalidProblem(
            @Schema(allowableValues = TYPE) String type, String title, int status) {

        static final String TYPE = "/problems/credential-invalid";

        CredentialInvalidProblem() {
            this(TYPE, "The code is not a valid ticket", 422);
        }
    }

    record WrongShowProblem(@Schema(allowableValues = TYPE) String type, String title, int status) {

        static final String TYPE = "/problems/wrong-show";

        WrongShowProblem() {
            this(TYPE, "The ticket is for another show", 422);
        }
    }
}
