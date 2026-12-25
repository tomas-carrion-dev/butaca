package com.butaca.core.ticketing.infrastructure;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Without validation annotations, because Spring prints the value that it rejects. {@link
 * HmacCredentialSigner} checks the key when the application starts.
 *
 * @param signingKey secret, in Base64. Null if nobody sets it
 */
@ConfigurationProperties("butaca.ticketing")
record TicketingProperties(@Nullable String signingKey) {

    /** Leaves the key out, because it is never logged. */
    @Override
    public String toString() {
        return "TicketingProperties[]";
    }
}
