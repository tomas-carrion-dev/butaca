package com.butaca.contracts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.butaca.contracts.catalog.GeneralAdmissionSection;
import com.butaca.contracts.catalog.NumberedSection;
import com.butaca.contracts.catalog.SalesPolicy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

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

    /** It takes the fields from the example, so a new field without its check also fails. */
    @ParameterizedTest
    @MethodSource("com.butaca.contracts.Examples#messagesAndTheirParts")
    void rejectAMissingField(Record example) {
        ObjectNode complete = json.valueToTree(example);
        Set<String> required = new HashSet<>(complete.propertyNames());
        required.remove("seat"); // The only optional one: general admission has no seats

        assertThat(required).isNotEmpty().allSatisfy(field -> {
            ObjectNode incomplete = complete.deepCopy().without(field);
            assertThatExceptionOfType(JacksonException.class)
                    .isThrownBy(() -> json.treeToValue(incomplete, example.getClass()));
        });
    }

    @Test
    void doNotChangeWithTheListsTheyWereCreatedFrom() {
        assertCopies(
                List.of(Examples.SEATED), list -> Examples.orderConfirmed(list).tickets());
        assertCopies(
                List.of(Examples.STALLS),
                list -> Examples.showPublished(list, List.of()).numberedSections());
        assertCopies(
                List.of(Examples.FLOOR),
                list -> Examples.showPublished(List.of(), list).generalAdmissionSections());
        assertCopies(
                List.of(Examples.SEAT),
                list -> new NumberedSection(Examples.STALLS.sectionId(), "Stalls", Examples.PRICE, list).seats());
    }

    private static <T> void assertCopies(List<T> content, UnaryOperator<List<T>> storeAndRead) {
        List<T> original = new ArrayList<>(content);
        List<T> stored = storeAndRead.apply(original);

        original.clear();

        assertThat(stored).isEqualTo(content);
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(stored::clear);
    }

    @Test
    void rejectAnOrderThatMixesTicketsWithAndWithoutSeat() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Examples.orderConfirmed(List.of(Examples.SEATED, Examples.STANDING)));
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
