package com.butaca.core.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SalesWindowTest {

    private final SalesWindow window =
            new SalesWindow(Instant.parse("2027-03-01T10:00:00Z"), Instant.parse("2027-03-20T21:00:00Z"));

    @ParameterizedTest
    @CsvSource({
        "2027-03-01T09:59:59.999Z, NOT_OPEN_YET",
        "2027-03-01T10:00:00Z,     OPEN",
        "2027-03-20T20:59:59.999Z, OPEN",
        "2027-03-20T21:00:00Z,     CLOSED",
    })
    void sellsFromTheOpeningUntilTheShowStarts(Instant now, SalesWindow.State expected) {
        assertThat(window.stateAt(now)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"2027-03-20T21:00:00Z, CLOSED", "2027-03-20T20:59:59Z, NOT_OPEN_YET"})
    void aShowThatStartedIsClosedEvenIfItsSaleNeverOpened(Instant now, SalesWindow.State expected) {
        var neverOpened = new SalesWindow(window.startsAt().plusSeconds(60), window.startsAt());

        assertThat(neverOpened.stateAt(now)).isEqualTo(expected);
    }
}
