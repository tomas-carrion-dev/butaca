package com.butaca.messaging;

import java.time.Duration;

/** A wait that doubles with each failure, up to a limit. */
record GrowingWait(Duration shortest, Duration longest) {

    /** @param failures at least one */
    Duration after(int failures) {
        var wait = shortest;
        for (int failure = 1; failure < failures && wait.compareTo(longest) < 0; failure++) {
            wait = wait.multipliedBy(2);
        }
        return wait.compareTo(longest) < 0 ? wait : longest;
    }
}
