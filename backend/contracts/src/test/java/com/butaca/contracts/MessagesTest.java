package com.butaca.contracts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.butaca.contracts.booking.ConfirmedTicket;
import com.butaca.contracts.catalog.GeneralAdmissionSection;
import com.butaca.contracts.catalog.NumberedSection;
import com.butaca.contracts.catalog.SalesPolicy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

class MessagesTest {

    private final JsonMapper json = JsonMapper.builder().build();

    /** The event registry stores messages as JSON and reads them again after a restart. */
    @ParameterizedTest
    @MethodSource("com.butaca.contracts.Examples#messages")
    void surviveBeingStoredAsJson(Record message) {
        String stored = json.writeValueAsString(message);

        assertThat(json.readValue(stored, message.getClass())).isEqualTo(message);
    }

    @ParameterizedTest
    @MethodSource("com.butaca.contracts.Examples#messages")
    void neverShowPersonalOrPaymentDataAsText(Record message) {
        assertThat(message.toString())
                .contains(Examples.HEADERS.messageId().toString())
                .doesNotContain(Examples.ATTENDEE, Examples.PAYMENT_TOKEN);
    }

    @Test
    void doNotChangeWithTheListTheyWereCreatedFrom() {
        List<ConfirmedTicket> tickets = new ArrayList<>(List.of(new ConfirmedTicket(Examples.ATTENDEE, null)));
        var message = Examples.orderConfirmed(tickets);

        tickets.clear();

        assertThat(message.tickets()).hasSize(1);
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> message.tickets().clear());
    }

    @Test
    void rejectAShowOrAnOrderWithNothingToSell() {
        assertThatIllegalArgumentException().isThrownBy(() -> Examples.showPublished(List.of(), List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> Examples.orderConfirmed(List.of()));
    }

    @Test
    void acceptAShowWithOnlyOneKindOfSection() {
        assertThat(Examples.showPublished(List.of(Examples.STALLS), List.of()).generalAdmissionSections())
                .isEmpty();
        assertThat(Examples.showPublished(List.of(), List.of(Examples.FLOOR)).numberedSections())
                .isEmpty();
    }

    @Test
    void rejectSectionsAndSeatsThatCannotExist() {
        var section = Examples.STALLS.sectionId();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new NumberedSection(section, "Stalls", Examples.PRICE, List.of()));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new GeneralAdmissionSection(section, "Floor", Examples.PRICE, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new Seat(Examples.SEAT.seatId(), "A", 0));
    }

    @Test
    void rejectAPolicyThatSellsNothingOrHasNoVersion() {
        var salesOpenAt = Examples.POLICY.salesOpenAt();

        assertThatIllegalArgumentException().isThrownBy(() -> new SalesPolicy(1, salesOpenAt, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SalesPolicy(0, salesOpenAt, 4));
    }
}
