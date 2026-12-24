package com.butaca.core.ticketing.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.ticketing.infrastructure.http.TicketDetails.TicketStatus;
import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.CredentialInvalidProblem;
import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.TicketAlreadyUsedProblem;
import com.butaca.core.ticketing.infrastructure.http.TicketingProblems.WrongShowProblem;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The snapshot comes from the types. This checks that Jackson writes them the same way. */
@JsonTest
class TicketingJsonTest {

    private static final UUID ID = new UUID(0, 1);
    private static final Instant DATE = Instant.parse("2027-03-20T21:00:00Z");
    private static final TicketSeat SEAT = new TicketSeat("A", 1);

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();

    @Autowired
    private JsonMapper json;

    @Test
    void writesTicketsAsTheSnapshotSays() {
        JsonNode middle = json.valueToTree(new TicketPage(List.of(ticket(SEAT), ticket(null)), "next"));
        JsonNode last = json.valueToTree(new TicketPage(List.of(), null));

        snapshot.assertDescribes("TicketPage", middle);
        snapshot.assertDescribes("TicketPage", last);
        assertThat(middle.at("/items/0/seat/row").asString()).isEqualTo("A");
        assertThat(middle.at("/items/1").has("seat")).isFalse();
        assertThat(last.has("nextCursor")).isFalse();
    }

    @Test
    void writesACredentialAsTheSnapshotSays() {
        snapshot.assertDescribes("CredentialDetails", json.valueToTree(new CredentialDetails("example-credential")));
    }

    @Test
    void writesACheckInAsTheSnapshotSays() {
        snapshot.assertDescribes("CheckInDetails", json.valueToTree(checkIn(SEAT)));
        snapshot.assertDescribes("CheckInDetails", json.valueToTree(checkIn(null)));
    }

    static Stream<Arguments> problems() {
        return Stream.of(
                arguments("409 /problems/ticket-already-used", new TicketAlreadyUsedProblem(DATE, true)),
                arguments("422 /problems/credential-invalid", new CredentialInvalidProblem()),
                arguments("422 /problems/wrong-show", new WrongShowProblem()));
    }

    @ParameterizedTest
    @MethodSource("problems")
    void writesEachProblemAsTheSnapshotSays(String statusAndType, Record problem) {
        JsonNode written = json.valueToTree(problem);

        snapshot.assertDescribesProblem(problem.getClass().getSimpleName(), written);
        assertThat(written.path("status").asString() + " "
                        + written.path("type").asString())
                .isEqualTo(statusAndType);
    }

    static Stream<Record> sensitiveValues() {
        return Stream.of(
                ticket(SEAT),
                new TicketPage(List.of(ticket(SEAT)), null),
                checkIn(SEAT),
                new CredentialDetails("example-credential"),
                new CheckInRequest(ID, ID, "example-credential"));
    }

    @ParameterizedTest
    @MethodSource("sensitiveValues")
    void neverPutsNamesOrCredentialsInALog(Record value) {
        assertThat(value.toString())
                .contains(value.getClass().getSimpleName())
                .doesNotContain("Example Person", "example-credential");
    }

    private static TicketDetails ticket(@Nullable TicketSeat seat) {
        return new TicketDetails(
                ID, ID, ID, "Example Show", "Example Hall", DATE, "Stalls", seat, "Example Person", TicketStatus.VALID);
    }

    private static CheckInDetails checkIn(@Nullable TicketSeat seat) {
        return new CheckInDetails(ID, "Example Person", "Stalls", seat, DATE);
    }
}
