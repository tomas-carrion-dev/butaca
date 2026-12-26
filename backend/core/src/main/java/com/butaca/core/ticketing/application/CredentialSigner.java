package com.butaca.core.ticketing.application;

import java.util.Optional;

/** Port: the signed content of the QR codes. It is never saved or logged. */
public interface CredentialSigner {

    String sign(TicketCredential credential);

    /** Empty for any text that {@link #sign} does not write, character by character. */
    Optional<TicketCredential> verify(String content);
}
