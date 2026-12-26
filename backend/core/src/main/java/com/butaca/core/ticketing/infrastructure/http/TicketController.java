package com.butaca.core.ticketing.infrastructure.http;

import com.butaca.core.ticketing.application.FindCredential;
import com.butaca.core.ticketing.application.ListTickets;
import com.butaca.core.ticketing.application.TicketId;
import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.InvalidCursorProblem;
import com.butaca.shared.BuyerId;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/tickets")
class TicketController {

    private final ListTickets listTickets;
    private final FindCredential findCredential;

    TicketController(ListTickets listTickets, FindCredential findCredential) {
        this.listTickets = listTickets;
        this.findCredential = findCredential;
    }

    @GetMapping
    TicketPage listTickets(
            BuyerId buyer,
            @RequestParam(required = false) @Size(max = 200) @Nullable String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return TicketPage.of(listTickets.list(buyer, cursor == null ? null : ticketOf(cursor), limit));
    }

    /** No browser or proxy may keep the content: whoever has it can enter. */
    @GetMapping("/{ticketId}/credential")
    CredentialDetails getCredential(BuyerId buyer, @PathVariable UUID ticketId, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
        return findCredential
                .find(new TicketId(ticketId), buyer)
                .map(CredentialDetails::new)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** The cursor is the last ticket of the page before. */
    private static TicketId ticketOf(String cursor) {
        try {
            var id = UUID.fromString(cursor);
            // Java also reads incomplete ids, such as 1-1-1-1-1
            if (id.toString().equalsIgnoreCase(cursor)) {
                return new TicketId(id);
            }
        } catch (IllegalArgumentException _) {
            // The answer is the same as for an incomplete id
        }
        throw new TicketingProblemException(new InvalidCursorProblem());
    }
}
