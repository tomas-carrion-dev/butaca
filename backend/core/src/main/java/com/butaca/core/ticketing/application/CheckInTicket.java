package com.butaca.core.ticketing.application;

import com.butaca.core.ticketing.application.CheckInResult.AlreadyUsed;
import com.butaca.core.ticketing.application.CheckInResult.AnotherShow;
import com.butaca.core.ticketing.application.CheckInResult.InvalidCredential;
import com.butaca.core.ticketing.application.Tickets.CheckIn;
import com.butaca.core.ticketing.application.Tickets.Usage;
import com.butaca.shared.ShowId;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Lets one person enter with each ticket. */
@Service
public class CheckInTicket {

    private final Tickets tickets;
    private final CredentialSigner signer;

    CheckInTicket(Tickets tickets, CredentialSigner signer) {
        this.tickets = tickets;
        this.signer = signer;
    }

    /** The signature goes first, so a forged code never reaches the database. */
    public CheckInResult checkIn(String content, ShowId show, UUID device) {
        return signer.verify(content)
                .map(credential -> checkIn(credential, show, device))
                .orElseGet(InvalidCredential::new);
    }

    private CheckInResult checkIn(TicketCredential credential, ShowId show, UUID device) {
        return tickets.checkIn(credential, show, device)
                .<CheckInResult>map(accepted -> accepted)
                .orElseGet(() -> tickets.findUsage(credential)
                        .map(usage -> reasonToReject(usage, show, device))
                        .orElseGet(InvalidCredential::new));
    }

    private static CheckInResult reasonToReject(Usage usage, ShowId show, UUID device) {
        if (!usage.show().equals(show)) {
            return new AnotherShow();
        }
        CheckIn first = Objects.requireNonNull(usage.firstCheckIn(), "A valid ticket was rejected");
        return new AlreadyUsed(first.at(), first.device().equals(device));
    }
}
