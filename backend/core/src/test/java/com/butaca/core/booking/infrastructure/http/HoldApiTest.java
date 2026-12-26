package com.butaca.core.booking.infrastructure.http;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.booking.BookingScenario;
import com.butaca.core.booking.BookingTest;
import com.butaca.core.booking.application.ExpireHolds;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Each answer of the endpoints of holds, compared with the snapshot. */
@BookingTest
class HoldApiTest {

    private static final BuyerId BUYER = new BuyerId(UUID.fromString("5b0f6f0e-6d0b-4c53-9d53-0f6a5c1f7a01"));

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();

    @Autowired
    private MockMvc api;

    @Autowired
    private BookingScenario scenario;

    @Autowired
    private PlaceHold placeHold;

    @Autowired
    private ExpireHolds expireHolds;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void holdsPlaces() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));

        var hold = assertHold(send(place(UUID.randomUUID(), show, 3)), 201);

        assertThat(hold.at("/showId").asString()).isEqualTo(show.id().value().toString());
        assertThat(hold.at("/sectionId").asString()).isEqualTo(sectionOf(show).toString());
        assertThat(hold.at("/status").asString()).isEqualTo("ACTIVE");
        assertThat(hold.at("/seats")).isEmpty();
        assertThat(hold.at("/quantity").asInt()).isEqualTo(3);
        assertThat(hold.at("/unitPrice/minorUnits").asLong()).isEqualTo(4500);
        assertThat(hold.at("/totalPrice/minorUnits").asLong()).isEqualTo(13_500);
        assertThat(Duration.between(instant(hold, "serverTime"), instant(hold, "expiresAt")))
                .isEqualTo(Duration.ofMinutes(10));
        assertThat(scenario.held(new SectionId(sectionOf(show)))).isEqualTo(3);
    }

    @Test
    void aRepeatedRequestGetsTheSameHoldEvenAfterTheSaleCloses() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var key = UUID.randomUUID();
        var first = assertHold(send(place(key, show, 3)), 201);
        scenario.startNow(show.id());

        var second = assertHold(send(place(key, show, 3)), 201);

        assertThat(second.at("/holdId")).isEqualTo(first.at("/holdId"));
        assertThat(second.at("/expiresAt")).isEqualTo(first.at("/expiresAt"));
        assertThat(scenario.held(new SectionId(sectionOf(show)))).isEqualTo(3);
        assertProblem(send(place(UUID.randomUUID(), show, 3)), 409, "SalesClosedProblem");
    }

    @Test
    void aRepeatedRequestShowsTheCurrentStatus() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var key = UUID.randomUUID();
        var hold = assertHold(send(place(key, show, 3)), 201).at("/holdId").asString();
        send(delete("/api/v1/holds/" + hold));

        var repeated = assertHold(send(place(key, show, 3)), 201);

        assertThat(repeated.at("/holdId").asString()).isEqualTo(hold);
        assertThat(repeated.at("/status").asString()).isEqualTo("RELEASED");
    }

    @Test
    void rejectsAKeyUsedWithAnotherContent() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var key = UUID.randomUUID();
        send(place(key, show, 3));

        assertProblem(send(place(key, show, 2)), 422, "IdempotencyKeyReusedProblem");
    }

    @Test
    void rejectsMoreThanWhatIsLeft() throws Exception {
        var show = scenario.create(aShow().generalAdmission(2));

        assertProblem(send(place(UUID.randomUUID(), show, 3)), 409, "NotEnoughStockProblem");
    }

    @Test
    void rejectsMoreThanTheLimitOfTheBuyer() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10).maxTicketsPerBuyer(4));
        send(place(UUID.randomUUID(), show, 3));

        var problem = assertProblem(send(place(UUID.randomUUID(), show, 2)), 422, "PurchaseLimitExceededProblem");

        assertThat(problem.at("/maxTicketsPerBuyer").asInt()).isEqualTo(4);
        assertThat(problem.at("/remaining").asInt()).isEqualTo(1);
    }

    @Test
    void rejectsAShowWhoseSaleHasNotOpened() throws Exception {
        var opening = Instant.now().plus(Duration.ofHours(1)).truncatedTo(ChronoUnit.MICROS);
        var show = scenario.create(aShow().generalAdmission(10).salesOpenAt(opening));

        var problem = assertProblem(send(place(UUID.randomUUID(), show, 1)), 409, "ShowNotOnSaleProblem");

        assertThat(instant(problem, "salesOpenAt")).isEqualTo(opening);
    }

    @Test
    void theSameRequestWhileTheFirstIsOpenMustWait() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var key = UUID.randomUUID();
        var first = new PlaceHold.Request(
                BUYER,
                key,
                show.id(),
                new SectionId(sectionOf(show)),
                request(show, 1).places());

        try (var otherConnection = Executors.newSingleThreadExecutor()) {
            var second = transaction.execute(open -> {
                placeHold.place(first);
                try {
                    return otherConnection
                            .submit(() -> send(place(key, show, 1)))
                            .get(20, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });

            assertProblem(second, 409, "RequestInProgressProblem");
            assertThat(second.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        }
        assertHold(send(place(key, show, 1)), 201);
        assertThat(scenario.held(new SectionId(sectionOf(show)))).isOne();
    }

    @Test
    void onlyARequestInProgressSaysWhenToRetry() throws Exception {
        var show = scenario.create(aShow().generalAdmission(1));

        assertThat(send(place(UUID.randomUUID(), show, 2)).getHeader(HttpHeaders.RETRY_AFTER))
                .isNull();
    }

    @Test
    void doesNotFindAnUnknownSectionOrOneOfAnotherShow() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var other = scenario.create(aShow().generalAdmission(10));

        assertNotFound(send(place(show.id(), UUID.randomUUID(), "\"quantity\": 1")));
        assertNotFound(send(place(show.id(), sectionOf(other), "\"quantity\": 1")));
    }

    @Test
    void rejectsPlacesThatDoNotFitTheSection() throws Exception {
        var generalAdmission = scenario.create(aShow().generalAdmission(10));
        var numbered = scenario.create(aShow().numbered(10));
        String seats = "\"seatIds\": [\"" + UUID.randomUUID() + "\"]";

        assertInvalid(send(place(generalAdmission.id(), sectionOf(generalAdmission), seats)), "seatIds");
        assertInvalid(send(place(UUID.randomUUID(), numbered, 1)), "quantity");
    }

    @Test
    void holdsSeatsAndShowsThemInOrderAlsoAfterReleasing() throws Exception {
        var show = scenario.create(aShow().numbered(30));
        var seats = seatsOf(show.sections().getFirst());

        // Seat 20 is the first one of the second row
        var hold = assertHold(send(placeSeats(show, seats.get(20), seats.get(9), seats.get(1))), 201);

        assertThat(hold.at("/quantity").asInt()).isEqualTo(3);
        assertThat(hold.at("/totalPrice/minorUnits").asLong()).isEqualTo(13_500);
        assertSeats(hold, seats.get(1), seats.get(9), seats.get(20));
        assertThat(hold.at("/seats/2/row").asString()).isEqualTo("R1");
        assertThat(hold.at("/seats/2/number").asInt()).isEqualTo(1);

        var id = new HoldId(UUID.fromString(hold.at("/holdId").asString()));
        assertSeats(assertHold(send(get(path(id))), 200), seats.get(1), seats.get(9), seats.get(20));
        send(delete(path(id)));
        var released = assertHold(send(get(path(id))), 200);
        assertThat(released.at("/status").asString()).isEqualTo("RELEASED");
        assertSeats(released, seats.get(1), seats.get(9), seats.get(20));
    }

    @Test
    void onlyAHoldWithSeatsNeedsASecondQuery() throws Exception {
        var generalAdmission = holdOf(BUYER, scenario.create(aShow().generalAdmission(10)));
        var numbered = scenario.create(aShow().numbered(10));
        var seats = seatsOf(numbered.sections().getFirst());
        var withSeats = scenario.hold(requestSeats(BUYER, numbered, seats));

        assertThat(SentQueries.count(() -> send(get(path(generalAdmission))))).isEqualTo(1);
        assertThat(SentQueries.count(() -> send(get(path(withSeats))))).isEqualTo(2);
    }

    @Test
    void rejectsTakenSeatsAndSaysWhichOnes() throws Exception {
        var show = scenario.create(aShow().numbered(5));
        var seats = seatsOf(show.sections().getFirst());
        scenario.hold(requestSeats(show, seats.subList(0, 2)));

        var problem = assertProblem(
                send(placeSeats(show, seats.get(0), seats.get(1), seats.get(2))), 409, "SeatsUnavailableProblem");

        assertThat(problem.at("/seatIds").valueStream().map(JsonNode::asString))
                .containsExactlyInAnyOrder(
                        seats.get(0).value().toString(), seats.get(1).value().toString());
    }

    @Test
    void rejectsSeatsOutsideTheSectionAndRepeatedOnes() throws Exception {
        var show = scenario.create(aShow().numbered(5).numbered(5));
        var seat = seatsOf(show.sections().getFirst()).getFirst();
        var foreign = seatsOf(show.sections().getLast()).getFirst();

        assertInvalid(send(placeSeats(show, seat, foreign)), "seatIds");
        assertInvalid(send(placeSeats(show, seat, new SeatId(UUID.randomUUID()))), "seatIds");
        assertInvalid(send(placeSeats(show, seat, seat)), "seatIds");
        assertThat(scenario.takenSeats(show.sections().getFirst().id())).isEmpty();
    }

    @Test
    void showsAHoldAsExpiredBeforeTheJobRuns() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var hold = holdOf(BUYER, show);
        assertThat(assertHold(send(get(path(hold))), 200).at("/status").asString())
                .isEqualTo("ACTIVE");

        scenario.endTimeOf(hold);

        assertThat(assertHold(send(get(path(hold))), 200).at("/status").asString())
                .isEqualTo("EXPIRED");
        assertThat(scenario.holdsWithStatus(new SectionId(sectionOf(show)), "ACTIVE"))
                .isOne();
    }

    @Test
    void releasesAHoldOnce() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var section = new SectionId(sectionOf(show));
        scenario.hold(request(show, 4));
        var hold = holdOf(BUYER, show);

        assertThat(send(delete(path(hold))).getStatus()).isEqualTo(204);
        assertThat(send(delete(path(hold))).getStatus()).isEqualTo(204);

        assertThat(scenario.held(section)).isEqualTo(4);
        assertThat(assertHold(send(get(path(hold))), 200).at("/status").asString())
                .isEqualTo("RELEASED");
    }

    @Test
    void releasingAnExpiredHoldChangesNothing() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var hold = holdOf(BUYER, show);
        scenario.endTimeOf(hold);
        expireHolds.expire();

        assertThat(send(delete(path(hold))).getStatus()).isEqualTo(204);

        assertThat(scenario.held(new SectionId(sectionOf(show)))).isZero();
        assertThat(assertHold(send(get(path(hold))), 200).at("/status").asString())
                .isEqualTo("EXPIRED");
    }

    /** The buyer already saw it as expired, and that status is final. */
    @Test
    void releasingAnExpiredHoldBeforeTheJobRunsLeavesItExpired() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var hold = holdOf(BUYER, show);
        scenario.endTimeOf(hold);

        assertThat(send(delete(path(hold))).getStatus()).isEqualTo(204);

        assertThat(scenario.held(new SectionId(sectionOf(show)))).isZero();
        assertThat(assertHold(send(get(path(hold))), 200).at("/status").asString())
                .isEqualTo("EXPIRED");
    }

    @Test
    void theHoldOfAnotherBuyerDoesNotExist() throws Exception {
        var show = scenario.create(aShow().generalAdmission(10));
        var foreign = holdOf(new BuyerId(UUID.randomUUID()), show);
        var unknown = new HoldId(UUID.randomUUID());

        for (var hold : new HoldId[] {foreign, unknown}) {
            assertNotFound(send(get(path(hold))));
            assertNotFound(send(delete(path(hold))));
        }
        assertThat(scenario.placesOfActiveHolds(new SectionId(sectionOf(show)))).isEqualTo(1);
    }

    private HoldId holdOf(BuyerId buyer, ShowInventory show) {
        var request = request(show, 1);
        return scenario.hold(new PlaceHold.Request(
                buyer, request.idempotencyKey(), request.show(), request.section(), request.places()));
    }

    private JsonNode assertHold(MockHttpServletResponse response, int status) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        var hold = json(response);
        snapshot.assertDescribes("HoldDetails", hold);
        return hold;
    }

    private JsonNode assertProblem(MockHttpServletResponse response, int status, String schema) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        var problem = json(response);
        snapshot.assertDescribesProblem(schema, problem);
        return problem;
    }

    private void assertInvalid(MockHttpServletResponse response, String field) throws Exception {
        var problem = assertProblem(response, 422, "ValidationProblem");
        assertThat(problem.at("/errors").findValuesAsString("field")).containsExactly(field);
    }

    private void assertNotFound(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).isEqualTo(404);
        snapshot.assertDescribes("ProblemDetail", json(response));
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request.with(buyer(BUYER.value().toString())))
                .andReturn()
                .getResponse();
    }

    private static MockHttpServletRequestBuilder place(UUID key, ShowInventory show, int quantity) {
        return place(show.id(), sectionOf(show), "\"quantity\": " + quantity, key);
    }

    /** In the first section. */
    private static MockHttpServletRequestBuilder placeSeats(ShowInventory show, SeatId... seats) {
        var ids = Arrays.stream(seats)
                .map(seat -> "\"" + seat.value() + "\"")
                .collect(Collectors.joining(", ", "[", "]"));
        return place(show.id(), sectionOf(show), "\"seatIds\": " + ids);
    }

    private static void assertSeats(JsonNode hold, SeatId... expected) {
        assertThat(hold.at("/seats").findValuesAsString("seatId"))
                .containsExactly(Arrays.stream(expected)
                        .map(seat -> seat.value().toString())
                        .toArray(String[]::new));
    }

    private static MockHttpServletRequestBuilder place(ShowId show, UUID section, String places) {
        return place(show, section, places, UUID.randomUUID());
    }

    private static MockHttpServletRequestBuilder place(ShowId show, UUID section, String places, UUID key) {
        return post("/api/v1/holds")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"showId": "%s", "sectionId": "%s", %s}""".formatted(show.value(), section, places));
    }

    private static String path(HoldId hold) {
        return "/api/v1/holds/" + hold.value();
    }

    private static UUID sectionOf(ShowInventory show) {
        return show.sections().getFirst().id().value();
    }

    private static Instant instant(JsonNode json, String field) {
        return Instant.parse(json.path(field).asString());
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return JsonMapper.shared().readTree(response.getContentAsString());
    }
}
