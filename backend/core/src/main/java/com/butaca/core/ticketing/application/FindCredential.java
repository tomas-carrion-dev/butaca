package com.butaca.core.ticketing.application;

import com.butaca.shared.BuyerId;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Gives a buyer the content of the QR code of one of their tickets. */
@Service
public class FindCredential {

    private final Tickets tickets;
    private final CredentialSigner signer;

    FindCredential(Tickets tickets, CredentialSigner signer) {
        this.tickets = tickets;
        this.signer = signer;
    }

    /** Empty also when the ticket belongs to another buyer. */
    public Optional<String> find(TicketId id, BuyerId buyer) {
        return tickets.findCredential(id, buyer).map(signer::sign);
    }
}
