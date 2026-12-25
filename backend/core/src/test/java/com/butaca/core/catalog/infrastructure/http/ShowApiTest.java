package com.butaca.core.catalog.infrastructure.http;

import static com.butaca.core.catalog.CatalogScenario.ORGANIZER;
import static com.butaca.core.catalog.CatalogScenario.json;
import static com.butaca.core.catalog.ShowJson.aShow;
import static com.butaca.core.catalog.ShowJson.inDays;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.butaca.contracts.Seat;
import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.catalog.CatalogScenario;
import com.butaca.core.catalog.CatalogTest;
import com.butaca.core.catalog.PublishedMessages;
import com.butaca.core.catalog.ShowJson;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** The answers about one show, compared with the snapshot, and the messages that they send. */
@CatalogTest
class ShowApiTest {

    private static final UUID UNKNOWN = new UUID(0, 1);

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();

    @Autowired
    private CatalogScenario scenario;

    @Autowired
    private PublishedMessages messages;

    @Test
    void createsADraftWithItsSectionsInOrder() throws Exception {
        var start = inDays(30);
        var opening = inDays(2);

        var response = scenario.create(aShow().startsAt(start)
                .salesOpenAt(opening)
                .generalAdmission("Floor", 3000, 500)
                .numbered("Stalls", 4500, 2, 3)
                .numbered("Balcony", 2000, 1, 4)
                .build());

        assertThat(response.getStatus()).isEqualTo(201);
        var show = json(response);
        snapshot.assertDescribes("ShowDetails", show);
        assertThat(show.at("/title").asString()).isEqualTo("Example Show");
        assertThat(show.at("/venue").asString()).isEqualTo("Example Hall");
        assertThat(show.at("/startsAt").asString()).isEqualTo(start.toString());
        assertThat(show.at("/salesPolicy/salesOpenAt").asString()).isEqualTo(opening.toString());
        assertThat(show.at("/salesPolicy/maxTicketsPerBuyer").asInt()).isEqualTo(4);
        assertThat(show.at("/sections").findValuesAsString("name")).containsExactly("Stalls", "Balcony", "Floor");
        assertThat(show.at("/sections").findValuesAsString("capacity")).containsExactly("6", "4", "500");
        assertThat(show.at("/sections/0/kind").asString()).isEqualTo("NUMBERED");
        assertThat(show.at("/sections/0/price/minorUnits").asInt()).isEqualTo(4500);
        assertThat(show.at("/sections/0/rows").findValuesAsString("label")).containsExactly("R1", "R2");
        assertThat(show.at("/sections/0/rows/1/seats").findValuesAsString("number"))
                .containsExactly("1", "2", "3");
        assertThat(show.at("/sections/2/kind").asString()).isEqualTo("GENERAL_ADMISSION");
        assertThat(show.at("/sections/2/rows")).isEmpty();
        assertThat(new HashSet<>(show.findValuesAsString("seatId"))).hasSize(10);
    }

    @Test
    void aDraftCannotBeOpened() throws Exception {
        assertNotFound(scenario.open(scenario.draft(aShow())));
        assertNotFound(scenario.open(UNKNOWN));
    }

    @Test
    void opensAPublishedShowAsItWasCreated() throws Exception {
        var created = json(scenario.create(aShow().numbered("Stalls", 4500, 12, 3)
                .numbered("Balcony", 2000, 1, 4)
                .generalAdmission("Floor", 3000, 500)
                .build()));
        var id = UUID.fromString(created.at("/showId").asString());
        scenario.publish(id, ORGANIZER);

        var response = scenario.open(id);

        assertThat(response.getStatus()).isEqualTo(200);
        snapshot.assertDescribes("ShowDetails", json(response));
        assertThat(json(response)).isEqualTo(created);
    }

    @Test
    void aShowThatStartedCanStillBeOpened() throws Exception {
        var show = scenario.published(aShow());
        scenario.startNow(show);

        assertThat(scenario.open(show).getStatus()).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 50})
    void opensAShowWithTwoQueriesForAnyNumberOfRows(int rows) throws Exception {
        var show = scenario.published(aShow().numbered("Stalls", 4500, rows, 5).numbered("Balcony", 2000, rows, 5));

        assertThat(HibernateQueries.count(() -> scenario.open(show))).isEqualTo(2);
    }

    @Test
    void theMessageHasEverythingThatBookingNeeds() throws Exception {
        var start = inDays(30);
        var opening = inDays(2);
        var show = scenario.published(aShow().startsAt(start)
                .salesOpenAt(opening)
                .numbered("Stalls", 4500, 2, 2)
                .generalAdmission("Floor", 3000, 500));

        var message = messages.published(show).getFirst();

        var saved = json(scenario.open(show));
        assertThat(message.title()).isEqualTo("Example Show");
        assertThat(message.venue()).isEqualTo("Example Hall");
        assertThat(message.startsAt()).isEqualTo(start);
        assertThat(message.salesPolicy().version()).isOne();
        assertThat(message.salesPolicy().salesOpenAt()).isEqualTo(opening);
        assertThat(message.salesPolicy().maxTicketsPerBuyer()).isEqualTo(4);
        assertThat(message.headers().messageId()).isNotEqualTo(message.headers().correlationId());
        var numbered = message.numberedSections().getFirst();
        assertThat(numbered.sectionId().value().toString())
                .isEqualTo(saved.at("/sections/0/sectionId").asString());
        assertThat(numbered.name()).isEqualTo("Stalls");
        assertThat(numbered.price().minorUnits()).isEqualTo(4500);
        assertThat(numbered.seats()).extracting(Seat::row).containsExactly("R1", "R1", "R2", "R2");
        assertThat(numbered.seats()).extracting(Seat::number).containsExactly(1, 2, 1, 2);
        assertThat(numbered.seats())
                .extracting(seat -> seat.seatId().value().toString())
                .containsExactlyElementsOf(saved.findValuesAsString("seatId"));
        var floor = message.generalAdmissionSections().getFirst();
        assertThat(floor.sectionId().value().toString())
                .isEqualTo(saved.at("/sections/1/sectionId").asString());
        assertThat(floor.name()).isEqualTo("Floor");
        assertThat(floor.capacity()).isEqualTo(500);
    }

    @Test
    void anotherOrganizerCannotPublishAShow() throws Exception {
        var show = scenario.draft(aShow());

        assertNotFound(scenario.publish(show, UUID.randomUUID()));
        assertNotFound(scenario.publish(UNKNOWN, ORGANIZER));

        assertThat(scenario.isPublished(show)).isFalse();
        assertThat(messages.published(show)).isEmpty();
    }

    @Test
    void changesThePolicyOfAPublishedShow() throws Exception {
        var show = scenario.published(aShow());
        var opening = inDays(3);

        var response = scenario.changePolicy(show, ORGANIZER, opening, 7);

        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(response.getContentAsString()).isEmpty();
        var policy = json(scenario.open(show)).at("/salesPolicy");
        assertThat(policy.at("/salesOpenAt").asString()).isEqualTo(opening.toString());
        assertThat(policy.at("/maxTicketsPerBuyer").asInt()).isEqualTo(7);
        var message = messages.policyChanges(show).getFirst().salesPolicy();
        assertThat(message.version()).isEqualTo(2);
        assertThat(message.salesOpenAt()).isEqualTo(opening);
        assertThat(message.maxTicketsPerBuyer()).isEqualTo(7);
    }

    /** The nanoseconds do not fit in the database. */
    @Test
    void theSamePolicyIsNotAChange() throws Exception {
        var show = scenario.published(aShow());
        var opening = inDays(3).plusNanos(123_456_789);

        scenario.changePolicy(show, ORGANIZER, opening, 7);
        var repeated = scenario.changePolicy(show, ORGANIZER, opening, 7);

        assertThat(repeated.getStatus()).isEqualTo(204);
        assertThat(messages.policyChanges(show)).hasSize(1);
        assertThat(scenario.policyInCatalog(show).version()).isEqualTo(2);
    }

    @Test
    void thePolicyOfADraftGoesInTheMessageThatPublishesIt() throws Exception {
        var show = scenario.draft(aShow());

        assertThat(scenario.changePolicy(show, ORGANIZER, inDays(3), 7).getStatus())
                .isEqualTo(204);
        scenario.publish(show, ORGANIZER);

        assertThat(messages.policyChanges(show)).isEmpty();
        var policy = messages.published(show).getFirst().salesPolicy();
        assertThat(policy.version()).isEqualTo(2);
        assertThat(policy.maxTicketsPerBuyer()).isEqualTo(7);
    }

    @Test
    void anotherOrganizerCannotChangeThePolicy() throws Exception {
        var show = scenario.published(aShow());
        var before = scenario.policyInCatalog(show);

        assertNotFound(scenario.changePolicy(show, UUID.randomUUID(), inDays(3), 7));
        assertNotFound(scenario.changePolicy(UNKNOWN, ORGANIZER, inDays(3), 7));

        assertThat(scenario.policyInCatalog(show)).isEqualTo(before);
        assertThat(messages.policyChanges(show)).isEmpty();
    }

    @Test
    void theSaleOpensBeforeTheShowStarts() throws Exception {
        var start = inDays(30);
        var show = scenario.published(aShow().startsAt(start));

        assertInvalid(scenario.changePolicy(show, ORGANIZER, start, 7), "salesOpenAt");
        assertInvalid(scenario.changePolicy(show, ORGANIZER, Instant.MIN, 7), "salesOpenAt");
        assertInvalid(scenario.changePolicy(show, ORGANIZER, inDays(3), 0), "maxTicketsPerBuyer");

        assertThat(scenario.policyInCatalog(show).version()).isOne();
        assertThat(messages.policyChanges(show)).isEmpty();
    }

    static Stream<Arguments> invalidShows() {
        var start = inDays(30);
        return Stream.of(
                Arguments.of("startsAt", aShow().startsAt(inDays(-1)).salesOpenAt(inDays(-2))),
                Arguments.of("startsAt", aShow().startsAt(Instant.MAX)),
                Arguments.of("salesPolicy.salesOpenAt", aShow().startsAt(start).salesOpenAt(start)),
                // Both are the same moment for the database
                Arguments.of(
                        "salesPolicy.salesOpenAt",
                        aShow().startsAt(start.plusNanos(200)).salesOpenAt(start.plusNanos(100))),
                Arguments.of("salesPolicy.salesOpenAt", aShow().salesOpenAt(Instant.MIN)),
                Arguments.of("title", aShow().title("Example\0Show")),
                Arguments.of("venue", aShow().venue("Example\nHall")));
    }

    @ParameterizedTest
    @MethodSource("invalidShows")
    void rejectsAShowThatCannotBeSaved(String field, ShowJson show) throws Exception {
        assertInvalid(scenario.create(show.build()), field);
    }

    @Test
    void rejectsTwoRowsWithTheSameLabel() throws Exception {
        var show = aShow().numbered("Stalls", 4500, 1, 3)
                .numbered("Balcony", 2000, 2, 3)
                .build();

        assertThat(scenario.create(show).getStatus()).isEqualTo(201);
        assertInvalid(scenario.create(show.replace("R2", "R1")), "numberedSections[1].rows");
        // A person cannot see the difference
        assertInvalid(scenario.create(show.replace("R2", "R1 ")), "numberedSections[1].rows");
    }

    @Test
    void anIdThatCannotBeReadIsABadRequest() throws Exception {
        var response = scenario.send(get("/api/v1/shows/example"));

        assertProblem(response, 400);
    }

    private void assertInvalid(MockHttpServletResponse response, String field) throws Exception {
        assertThat(response.getStatus()).isEqualTo(422);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        JsonNode problem = json(response);
        snapshot.assertDescribesProblem("ValidationProblem", problem);
        assertThat(problem.at("/type").asString()).isEqualTo("/problems/validation-failed");
        assertThat(problem.at("/errors").findValuesAsString("field")).isEqualTo(List.of(field));
    }

    private void assertNotFound(MockHttpServletResponse response) throws Exception {
        assertProblem(response, 404);
    }

    private void assertProblem(MockHttpServletResponse response, int status) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        snapshot.assertDescribes("ProblemDetail", json(response));
    }
}
