package com.butaca.core.ticketing.infrastructure;

import com.butaca.core.ticketing.application.CredentialSigner;
import com.butaca.core.ticketing.application.TicketCredential;
import com.butaca.core.ticketing.application.TicketId;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Writes {@code BT1.<data>.<signature>}. The data is the id of the ticket and the version of the
 * credential. A shared key is enough, because only Ticketing signs and verifies.
 */
@Component
class HmacCredentialSigner implements CredentialSigner {

    private static final String FORMAT = "BT1";
    private static final String DATA_START = FORMAT + ".";
    private static final String ALGORITHM = "HmacSHA256";
    private static final int SHORTEST_KEY_IN_BYTES = 32;
    private static final int DATA_BYTES = 2 * Long.BYTES + Integer.BYTES;
    private static final int DATA_CHARACTERS = 27;
    private static final int CONTENT_CHARACTERS = 75;
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final SecretKey key;

    HmacCredentialSigner(TicketingProperties properties) {
        this.key = new SecretKeySpec(decodeKey(properties.signingKey()), ALGORITHM);
    }

    @Override
    public String sign(TicketCredential credential) {
        UUID ticket = credential.ticket().value();
        byte[] data = ByteBuffer.allocate(DATA_BYTES)
                .putLong(ticket.getMostSignificantBits())
                .putLong(ticket.getLeastSignificantBits())
                .putInt(credential.version())
                .array();
        return DATA_START + ENCODER.encodeToString(data) + "." + ENCODER.encodeToString(signatureOf(data));
    }

    /**
     * Writes the whole text again and compares it. Comparing the decoded bytes would accept altered
     * codes, because Base64 ignores some bits of the last character of each part.
     */
    @Override
    public Optional<TicketCredential> verify(String content) {
        return read(content)
                .filter(credential -> MessageDigest.isEqual(
                        sign(credential).getBytes(StandardCharsets.UTF_8), content.getBytes(StandardCharsets.UTF_8)));
    }

    /** What the text says, without knowing yet if it is true. */
    private static Optional<TicketCredential> read(String content) {
        if (content.length() != CONTENT_CHARACTERS) {
            return Optional.empty();
        }
        byte[] data;
        try {
            data = Base64.getUrlDecoder()
                    .decode(content.substring(DATA_START.length(), DATA_START.length() + DATA_CHARACTERS));
        } catch (IllegalArgumentException _) {
            // Anyone can show any QR code at the door, so this is an expected answer
            return Optional.empty();
        }
        if (data.length != DATA_BYTES) {
            return Optional.empty();
        }
        var buffer = ByteBuffer.wrap(data);
        var ticket = new TicketId(new UUID(buffer.getLong(), buffer.getLong()));
        return Optional.of(new TicketCredential(ticket, buffer.getInt()));
    }

    private byte[] signatureOf(byte[] data) {
        try {
            // A new one each time, because it cannot be shared between threads
            var mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            mac.update(FORMAT.getBytes(StandardCharsets.US_ASCII));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Every Java platform has " + ALGORITHM, e);
        }
    }

    private static byte[] decodeKey(@Nullable String base64) {
        if (base64 == null || base64.isEmpty()) {
            throw invalidKey("is missing");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException _) {
            // Without the cause: its message has a character of the key
            throw invalidKey("is not Base64");
        }
        if (key.length < SHORTEST_KEY_IN_BYTES) {
            throw invalidKey("is too short");
        }
        return key;
    }

    private static IllegalStateException invalidKey(String problem) {
        return new IllegalStateException(
                "butaca.ticketing.signing-key %s. Set BUTACA_TICKET_SIGNING_KEY to at least %d random bytes in Base64"
                        .formatted(problem, SHORTEST_KEY_IN_BYTES));
    }
}
