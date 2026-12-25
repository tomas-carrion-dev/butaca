package com.butaca.core.booking.infrastructure.http;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.booking.BookingScenario;
import com.butaca.core.booking.BookingTest;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@BookingTest
class AvailabilityApiTest {

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();

    @Autowired
    private MockMvc api;

    @Autowired
    private BookingScenario scenario;

    @Test
    void saysWhatIsLeftInEachSection() throws Exception {
        var show = scenario.create(aShow().generalAdmission(100).numbered(20).generalAdmission(5));
        var first = show.sections().getFirst().id();
        scenario.hold(request(show, 30));
        scenario.sell(first, 6);

        var response = availability(show.id());

        assertThat(response.getStatus()).isEqualTo(200);
        var body = JsonMapper.shared().readTree(response.getContentAsString());
        snapshot.assertDescribes("ShowAvailability", body);
        assertThat(availableBySection(body))
                .isEqualTo(Map.of(
                        first.value().toString(), 64,
                        show.sections().get(1).id().value().toString(), 20,
                        show.sections().get(2).id().value().toString(), 5));
    }

    @Test
    void doesNotFindAnUnknownShow() throws Exception {
        var response = availability(new ShowId(UUID.randomUUID()));

        assertThat(response.getStatus()).isEqualTo(404);
        snapshot.assertDescribes("ProblemDetail", JsonMapper.shared().readTree(response.getContentAsString()));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 30})
    void needsOneQueryForAnyNumberOfSections(int sections) throws Exception {
        var builder = aShow();
        for (int section = 0; section < sections; section++) {
            builder.generalAdmission(10);
        }
        var show = scenario.create(builder);

        assertThat(queriesOf(() -> availability(show.id()))).isEqualTo(1);
    }

    @Test
    void needsOneQueryForThousandsOfSeats() throws Exception {
        var show = scenario.create(aShow().numbered(5_000).generalAdmission(100));
        var numbered = show.sections().getFirst();
        var taken = seatsOf(numbered).subList(0, 60);
        scenario.hold(requestSeats(show, taken));
        scenario.sell(show.sections().getLast().id(), 40);

        assertThat(queriesOf(() -> availability(show.id()))).isEqualTo(1);

        var body = JsonMapper.shared().readTree(availability(show.id()).getContentAsString());
        snapshot.assertDescribes("ShowAvailability", body);
        assertThat(availableBySection(body))
                .isEqualTo(Map.of(
                        numbered.id().value().toString(), 4_940,
                        show.sections().getLast().id().value().toString(), 60));
        assertThat(unavailableSeats(body, numbered.id()))
                .containsExactlyInAnyOrderElementsOf(
                        taken.stream().map(seat -> seat.value().toString()).toList());
        assertThat(unavailableSeats(body, show.sections().getLast().id())).isEmpty();
    }

    private static List<String> unavailableSeats(JsonNode body, SectionId section) {
        return body.at("/sections")
                .valueStream()
                .filter(candidate -> candidate
                        .path("sectionId")
                        .asString()
                        .equals(section.value().toString()))
                .flatMap(candidate -> candidate.path("unavailableSeatIds").valueStream())
                .map(JsonNode::asString)
                .toList();
    }

    private interface Request {
        MockHttpServletResponse send() throws Exception;
    }

    /** Spring logs each statement that it sends. Only this thread counts: MockMvc answers in it. */
    private static long queriesOf(Request request) throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
        var statements = new ListAppender<ILoggingEvent>();
        var level = logger.getLevel();
        statements.start();
        logger.setLevel(Level.DEBUG);
        logger.addAppender(statements);
        try {
            assertThat(request.send().getStatus()).isEqualTo(200);
        } finally {
            logger.detachAppender(statements);
            logger.setLevel(level);
        }
        return statements.list.stream()
                .filter(event ->
                        event.getThreadName().equals(Thread.currentThread().getName()))
                .filter(event -> event.getFormattedMessage().startsWith("Executing prepared SQL statement"))
                .count();
    }

    private static Map<String, Integer> availableBySection(JsonNode body) {
        return body.at("/sections")
                .valueStream()
                .collect(Collectors.toMap(
                        section -> section.path("sectionId").asString(),
                        section -> section.path("available").asInt()));
    }

    private MockHttpServletResponse availability(ShowId show) throws Exception {
        return api.perform(get("/api/v1/shows/" + show.value() + "/availability"))
                .andReturn()
                .getResponse();
    }
}
