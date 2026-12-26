package com.butaca.core.catalog.infrastructure.http;

import com.butaca.core.catalog.application.Shows.Position;
import com.butaca.shared.ShowId;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/** Writes the place of a show in the list as a text that fits in an address, and reads it back. */
final class ShowCursor {

    /** The start in microseconds, which is the precision of the database, and the two halves of the id. */
    private static final int BYTES = 3 * Long.BYTES;

    private ShowCursor() {}

    static String write(Position position) {
        var id = position.id().value();
        var bytes = ByteBuffer.allocate(BYTES)
                .putLong(ChronoUnit.MICROS.between(Instant.EPOCH, position.startsAt()))
                .putLong(id.getMostSignificantBits())
                .putLong(id.getLeastSignificantBits());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.array());
    }

    /** Empty if the text is not a cursor. */
    static Optional<Position> read(String cursor) {
        byte[] bytes;
        try {
            bytes = Base64.getUrlDecoder().decode(cursor);
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
        if (bytes.length != BYTES) {
            return Optional.empty();
        }
        var values = ByteBuffer.wrap(bytes);
        long micros = values.getLong();
        // No list has shows that old, and PostgreSQL cannot read the oldest ones
        if (micros < 0) {
            return Optional.empty();
        }
        var startsAt = Instant.EPOCH.plus(micros, ChronoUnit.MICROS);
        return Optional.of(new Position(startsAt, new ShowId(new UUID(values.getLong(), values.getLong()))));
    }
}
