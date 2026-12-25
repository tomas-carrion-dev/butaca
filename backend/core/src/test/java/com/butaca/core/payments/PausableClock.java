package com.butaca.core.payments;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;

/** Payments reads it when it saves a request and again just before sending it. */
final class PausableClock extends Clock {

    private final Clock clock;
    private final AtomicReference<@Nullable Pause> next = new AtomicReference<>();
    private volatile Duration ahead = Duration.ZERO;

    PausableClock(Clock clock) {
        this.clock = clock;
    }

    private static final class Pause {

        private final Duration length;
        private final Runnable meanwhile;
        private volatile boolean requestSaved;

        Pause(Duration length, Runnable meanwhile) {
            this.length = length;
            this.meanwhile = meanwhile;
        }
    }

    /** The next request waits between both readings, while something else happens. */
    void pauseBeforeSending(Duration length, Runnable meanwhile) {
        next.set(new Pause(length, meanwhile));
    }

    @Override
    public Instant instant() {
        var pause = next.get();
        if (pause != null && !pause.requestSaved) {
            pause.requestSaved = true;
        } else if (pause != null) {
            next.set(null);
            pause.meanwhile.run();
            ahead = ahead.plus(pause.length);
        }
        return clock.instant().plus(ahead);
    }

    @Override
    public ZoneId getZone() {
        return clock.getZone();
    }

    @Override
    public Clock withZone(ZoneId zone) {
        throw new UnsupportedOperationException();
    }
}
