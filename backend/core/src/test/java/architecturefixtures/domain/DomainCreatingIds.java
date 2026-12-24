package architecturefixtures.domain;

import java.util.UUID;

class DomainCreatingIds {

    UUID next() {
        return UUID.randomUUID();
    }
}
