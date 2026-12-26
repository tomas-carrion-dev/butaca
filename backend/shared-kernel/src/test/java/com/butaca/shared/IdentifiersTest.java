package com.butaca.shared;

import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class IdentifiersTest {

    static Stream<Function<UUID, Record>> identifiers() {
        return Stream.of(ShowId::new, SectionId::new, SeatId::new, BuyerId::new, OrganizerId::new, OrderId::new);
    }

    @ParameterizedTest
    @MethodSource("identifiers")
    void neverHoldNull(Function<UUID, Record> identifier) {
        assertThatNullPointerException().isThrownBy(() -> identifier.apply(null));
    }
}
