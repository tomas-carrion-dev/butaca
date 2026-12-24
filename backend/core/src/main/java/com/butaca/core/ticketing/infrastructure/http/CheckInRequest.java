package com.butaca.core.ticketing.infrastructure.http;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * @param showId the show at this door
 * @param deviceId chosen by the device. It only tells a repeated scan from a copied code
 * @param credential the content of the QR code, as it was read
 */
record CheckInRequest(
        @NotNull UUID showId,
        @NotNull UUID deviceId,
        @NotBlank @Size(max = LONGEST_QR_CONTENT) String credential) {

    /** No QR code holds more, so any code from elsewhere gets the answer of an invalid credential. */
    static final int LONGEST_QR_CONTENT = 7_089;

    /** Leaves the credential out, because it is never logged. */
    @Override
    public String toString() {
        return "CheckInRequest[showId=%s, deviceId=%s]".formatted(showId, deviceId);
    }
}
