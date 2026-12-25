package com.butaca.core.ticketing.infrastructure.http;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.Accounts.gateStaff;
import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.core.ticketing.TicketingTest;
import com.butaca.core.ticketing.application.TicketId;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SeatId;
import com.butaca.shared.ShowId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Each answer of the endpoints of Ticketing, compared with the snapshot. */
@TicketingTest
class TicketApiTest {

    private static final String GATE_STAFF = "e7a4c3d2-1f5b-4b9c-a6d8-7b3e1c8f7a03";

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();
    private final BuyerId buyer = new BuyerId(UUID.randomUUID());

    @Autowired
    private MockMvc api;

    @Autowired
    private TicketingScenario scenario;

    @Test
    void showsATicket() throws Exception {
        var order = scenario.issue(anOrder().buyer(buyer).seats(List.of(new SeatId(UUID.randomUUID()))));
        checkIn(scenario.codeOf(order), order.show().id(), UUID.randomUUID());
        scenario.issue(anOrder().buyer(buyer).withoutSeats(1));

        var items = page(list()).at("/items");

        assertThat(items).hasSize(2);
        assertThat(items.at("/0").has("seat")).isFalse();
        assertThat(items.at("/0/status").asString()).isEqualTo("VALID");
        var seated = items.at("/1");
        assertThat(seated.at("/ticketId").asString())
                .isEqualTo(scenario.ticketsOf(order.id()).getFirst().value().toString());
        assertThat(seated.at("/orderId").asString())
                .isEqualTo(order.id().value().toString());
        assertThat(seated.at("/showId").asString())
                .isEqualTo(order.show().id().value().toString());
        assertThat(seated.at("/showTitle").asString()).isEqualTo("Example Show");
        assertThat(seated.at("/venue").asString()).isEqualTo("Example Hall");
        assertThat(seated.at("/showStartsAt").asString()).isEqualTo("2027-03-20T21:00:00Z");
        assertThat(seated.at("/sectionName").asString()).isEqualTo("Stalls");
        assertThat(seated.at("/seat/row").asString()).isEqualTo("A");
        assertThat(seated.at("/seat/number").asInt()).isEqualTo(1);
        assertThat(seated.at("/attendeeName").asString()).isEqualTo("Example Person");
        assertThat(seated.at("/status").asString()).isEqualTo("USED");
    }

    @Test
    void walksThroughThePagesNewestFirst() throws Exception {
        var own = new ArrayList<TicketId>();
        for (int order = 0; order < 3; order++) {
            own.addAll(scenario.ticketsOf(
                    scenario.issue(anOrder().buyer(buyer).withoutSeats(2)).id()));
            scenario.issue(anOrder().withoutSeats(1));
        }

        var found = new ArrayList<String>();
        var sizes = new ArrayList<Integer>();
        JsonNode page = page(list().param("limit", "2"));
        while (page.has("nextCursor")) {
            sizes.add(page.at("/items").size());
            found.addAll(idsOf(page));
            page = page(list().param("limit", "2")
                    .param("cursor", page.at("/nextCursor").asString()));
        }
        sizes.add(page.at("/items").size());
        found.addAll(idsOf(page));

        assertThat(sizes).containsExactly(2, 2, 2);
        assertThat(found)
                .containsExactlyElementsOf(own.stream()
                        .map(ticket -> ticket.value().toString())
                        .sorted(Comparator.reverseOrder())
                        .toList());
    }

    @Test
    void aBuyerWithoutTicketsGetsAnEmptyPage() throws Exception {
        scenario.issue(anOrder().withoutSeats(1));

        var page = page(list());

        assertThat(page.at("/items")).isEmpty();
        assertThat(page.has("nextCursor")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 100})
    void needsOneQueryForAnyNumberOfTickets(int tickets) throws Exception {
        scenario.issue(anOrder().buyer(buyer).withoutSeats(tickets));

        assertThat(queriesOf(list().param("limit", "100"))).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"next", "", "1-1-1-1-1"})
    void rejectsACursorThatIsNotAnId(String cursor) throws Exception {
        var problem = problem(send(list().param("cursor", cursor)), 422, "ValidationProblem");

        assertThat(problem.at("/type").asString()).isEqualTo("/problems/validation-failed");
        assertThat(problem.at("/errors").findValuesAsString("field")).containsExactly("cursor");
    }

    @Test
    void givesTheCredentialOnlyToItsBuyer() throws Exception {
        var order = scenario.issue(anOrder().buyer(buyer).withoutSeats(1));
        var path =
                "/api/v1/tickets/" + scenario.ticketsOf(order.id()).getFirst().value() + "/credential";

        var response = send(get(path).with(buyer(buyer.value().toString())));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeaders("Cache-Control")).containsExactly("no-store");
        var credential = json(response);
        snapshot.assertDescribes("CredentialDetails", credential);
        assertThat(credential.at("/content").asString()).isEqualTo(scenario.codeOf(order));
        assertNotFound(send(get(path).with(buyer(UUID.randomUUID().toString()))));
        assertNotFound(send(get("/api/v1/tickets/" + UUID.randomUUID() + "/credential")
                .with(buyer(buyer.value().toString()))));
    }

    @Test
    void letsAPersonInOnce() throws Exception {
        var order = scenario.issue(anOrder().seats(List.of(new SeatId(UUID.randomUUID()))));
        String code = scenario.codeOf(order);
        var show = order.show().id();
        var device = UUID.randomUUID();

        var response = checkIn(code, show, device);

        assertThat(response.getStatus()).isEqualTo(201);
        var entry = json(response);
        snapshot.assertDescribes("CheckInDetails", entry);
        assertThat(entry.at("/ticketId").asString())
                .isEqualTo(scenario.ticketsOf(order.id()).getFirst().value().toString());
        assertThat(entry.at("/attendeeName").asString()).isEqualTo("Example Person");
        assertThat(entry.at("/sectionName").asString()).isEqualTo("Stalls");
        assertThat(entry.at("/seat/row").asString()).isEqualTo("A");
        assertThat(entry.at("/seat/number").asInt()).isEqualTo(1);
        assertAlreadyUsed(checkIn(code, show, device), entry, true);
        assertAlreadyUsed(checkIn(code, show, UUID.randomUUID()), entry, false);
    }

    @Test
    void rejectsATicketForAnotherShow() throws Exception {
        var order = scenario.issue(anOrder().withoutSeats(1));
        String code = scenario.codeOf(order);
        var otherShow = new ShowId(UUID.randomUUID());

        problem(checkIn(code, otherShow, UUID.randomUUID()), 422, "WrongShowProblem");
        assertThat(checkIn(code, order.show().id(), UUID.randomUUID()).getStatus())
                .isEqualTo(201);
        problem(checkIn(code, otherShow, UUID.randomUUID()), 422, "WrongShowProblem");
    }

    @Test
    void rejectsACodeThatIsNotATicket() throws Exception {
        problem(
                checkIn("example-credential", new ShowId(UUID.randomUUID()), UUID.randomUUID()),
                422,
                "CredentialInvalidProblem");
    }

    private void assertAlreadyUsed(MockHttpServletResponse response, JsonNode entry, boolean sameDevice)
            throws Exception {
        var problem = problem(response, 409, "TicketAlreadyUsedProblem");
        assertThat(problem.at("/firstCheckInAt")).isEqualTo(entry.at("/checkedInAt"));
        assertThat(problem.at("/sameDevice").asBoolean()).isEqualTo(sameDevice);
    }

    /** Spring logs each statement that it sends. Only this thread counts: MockMvc answers in it. */
    private long queriesOf(MockHttpServletRequestBuilder request) throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
        var statements = new ListAppender<ILoggingEvent>();
        var level = logger.getLevel();
        statements.start();
        logger.setLevel(Level.DEBUG);
        logger.addAppender(statements);
        try {
            assertThat(send(request).getStatus()).isEqualTo(200);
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

    private MockHttpServletRequestBuilder list() {
        return get("/api/v1/tickets").with(buyer(buyer.value().toString()));
    }

    private JsonNode page(MockHttpServletRequestBuilder request) throws Exception {
        var response = send(request);
        assertThat(response.getStatus()).isEqualTo(200);
        var page = json(response);
        snapshot.assertDescribes("TicketPage", page);
        return page;
    }

    private static List<String> idsOf(JsonNode page) {
        return page.at("/items").findValuesAsString("ticketId");
    }

    private MockHttpServletResponse checkIn(String code, ShowId show, UUID device) throws Exception {
        return send(post("/api/v1/check-ins")
                .with(gateStaff(GATE_STAFF))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"showId": "%s", "deviceId": "%s", "credential": "%s"}""".formatted(show.value(), device, code)));
    }

    private JsonNode problem(MockHttpServletResponse response, int status, String schema) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        var problem = json(response);
        snapshot.assertDescribesProblem(schema, problem);
        return problem;
    }

    private void assertNotFound(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getHeaders("Cache-Control")).containsExactly("no-store");
        snapshot.assertDescribes("ProblemDetail", json(response));
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse();
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return JsonMapper.shared().readTree(response.getContentAsString());
    }
}
