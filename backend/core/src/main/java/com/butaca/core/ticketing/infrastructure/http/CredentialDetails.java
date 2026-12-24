package com.butaca.core.ticketing.infrastructure.http;

/** @param content of the QR code. Whoever has it can enter */
record CredentialDetails(String content) {

    /** Leaves the content out, because it is never logged. */
    @Override
    public String toString() {
        return "CredentialDetails[]";
    }
}
