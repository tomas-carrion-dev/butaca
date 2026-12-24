package architecturefixtures.domain;

import java.time.Instant;

class DomainReadingClock {

    Instant expiry() {
        return Instant.now();
    }
}
