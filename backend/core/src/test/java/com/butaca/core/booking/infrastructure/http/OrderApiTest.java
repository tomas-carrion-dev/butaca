package com.butaca.core.booking.infrastructure.http;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.booking.BookingScenario;
import com.butaca.core.booking.BookingTest;
import com.butaca.core.booking.OrderScenario;
import com.butaca.core.booking.SentMessages;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.ReleaseHold;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Every answer of the orders, and of a hold that has one, against the OpenAPI snapshot. */
@BookingTest
class OrderApiTest {

    private static final String ORDERS = "/api/v1/orders";
    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();
    private final BuyerId buyer = new BuyerId(UUID.randomUUID());

    @Autowired
    private MockMvc api;

    @Autowired
    private BookingScenario booking;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private SentMessages sent;

    @Autowired
    private ReleaseHold releaseHold;

    @Autowired
    private TransactionTemplate transaction;

    private ShowInventory show;

    @BeforeEach
    void createShow() {
        show = booking.create(aShow().generalAdmission(1_000));
    }

    @Test
    void startsAnOrder() throws Exception {
        var hold = hold(2);

        var response = send(pay(UUID.randomUUID(), hold, 2));

        var order = assertOrder(response, 202);
        assertThat(response.getHeader(HttpHeaders.LOCATION))
                .isEqualTo(ORDERS + "/" + order.at("/orderId").asString());
        assertThat(order.at("/showId").asString()).isEqualTo(show.id().value().toString());
        assertThat(order.at("/showTitle").asString()).isEqualTo("Example Show");
        assertThat(order.at("/sectionName").asString()).isEqualTo("Floor");
        assertThat(order.at("/quantity").asInt()).isEqualTo(2);
        assertThat(order.at("/totalPrice/minorUnits").asLong()).isEqualTo(9_000);
        assertThat(order.at("/totalPrice/currency").asString()).isEqualTo("EUR");
        assertThat(order.at("/status").asString()).isEqualTo("AUTHORIZING");
        assertThat(order.has("failureReason")).isFalse();
        assertThat(assertOrder(send(get(response.getHeader(HttpHeaders.LOCATION))), 200))
                .isEqualTo(order);
    }

    @Test
    void theMessageOfAnOrderHasTheIdOfItsRequest() throws Exception {
        var response = send(pay(UUID.randomUUID(), hold(1), 1));

        var order = idOf(assertOrder(response, 202));
        orders.awaitDelivery(order);
        assertThat(sent.of(order, AuthorizePayment.class))
                .extracting(message -> message.headers().correlationId().toString())
                .containsExactly(response.getHeader("X-Correlation-Id"));
    }

    @Test
    void aRepeatedRequestShowsTheCurrentStatus() throws Exception {
        var hold = hold(1);
        var key = UUID.randomUUID();
        var first = assertOrder(send(pay(key, hold, 1)), 202);
        orders.answer(idOf(first), OrderMessage.PAYMENT_DECLINED);

        var second = assertOrder(send(pay(key, hold, 1)), 202);

        assertThat(second.at("/orderId")).isEqualTo(first.at("/orderId"));
        assertThat(second.at("/status").asString()).isEqualTo("CANCELLED");
        assertThat(second.at("/failureReason").asString()).isEqualTo("PAYMENT_DECLINED");
    }

    @Test
    void rejectsAKeyWithAnotherContent() throws Exception {
        var key = UUID.randomUUID();
        assertOrder(send(pay(key, hold(1), 1)), 202);

        assertProblem(send(pay(key, hold(1), 1)), 422, "IdempotencyKeyReusedProblem");
    }

    @Test
    void doesNotPayAHoldWhoseTimeIsOver() throws Exception {
        var hold = hold(1);
        booking.endTimeOf(hold);

        assertProblem(send(pay(UUID.randomUUID(), hold, 1)), 409, "HoldExpiredProblem");
        assertThat(orders.statusOf(hold)).isEqualTo("ACTIVE");
    }

    @Test
    void doesNotPayAHoldThatIsReleasedOrInAnOrder() throws Exception {
        var released = hold(1);
        releaseHold.release(released, buyer);
        var paid = hold(1);
        assertOrder(send(pay(UUID.randomUUID(), paid, 1)), 202);

        assertProblem(send(pay(UUID.randomUUID(), released, 1)), 409, "HoldNotActiveProblem");
        assertProblem(send(pay(UUID.randomUUID(), paid, 1)), 409, "HoldNotActiveProblem");
        assertThat(orders.ordersOf(released)).isZero();
    }

    @Test
    void doesNotFindTheHoldOfAnotherBuyer() throws Exception {
        var foreign = booking.hold(request(show, 1));

        assertNotFound(send(pay(UUID.randomUUID(), foreign, 1)));
        assertNotFound(send(pay(UUID.randomUUID(), new HoldId(UUID.randomUUID()), 1)));
        assertThat(orders.statusOf(foreign)).isEqualTo("ACTIVE");
    }

    /** The rejection leaves the hold as it was, so the same key works with the right attendees. */
    @ParameterizedTest
    @ValueSource(ints = {1, 3})
    void needsOneAttendeeForEachPlace(int attendees) throws Exception {
        var hold = hold(2);
        var key = UUID.randomUUID();

        assertInvalid(send(pay(key, hold, attendees)), "attendees");

        assertThat(orders.statusOf(hold)).isEqualTo("ACTIVE");
        assertOrder(send(pay(key, hold, 2)), 202);
    }

    /** PostgreSQL cannot save the character zero, which JSON allows. */
    @ParameterizedTest
    @ValueSource(strings = {"\\u0000", "\\n", "\\u0085"})
    void rejectsANameWithAControlCharacter(String character) throws Exception {
        var hold = hold(1);

        assertInvalid(send(payWith(hold, "Ann" + character, OrderScenario.TOKEN)), "attendees[0].name");

        assertThat(orders.statusOf(hold)).isEqualTo("ACTIVE");
    }

    /** Half of a pair, which is not text on its own. */
    @Test
    void acceptsAnyOtherCharacterInAName() throws Exception {
        assertOrder(send(payWith(hold(1), "Zoë \\uD83D\\uDE00", OrderScenario.TOKEN)), 202);
        assertOrder(send(payWith(hold(1), "Ann\\uD83D", OrderScenario.TOKEN)), 202);
    }

    /** Booking does not save the token, so Payments gets it as it came and decides. */
    @Test
    void sendsTheTokenAsItCame() throws Exception {
        var order = idOf(assertOrder(send(payWith(hold(1), "Ann", "tok\\u0000\\n")), 202));

        orders.awaitDelivery(order);

        assertThat(sent.of(order, AuthorizePayment.class))
                .singleElement()
                .satisfies(message -> assertThat(message.paymentToken()).isEqualTo("tok\0\n"));
    }

    /** It waits for the hold of the first request, longer than PostgreSQL allows. */
    @Test
    void saysThatTheSameRequestIsInProgress() throws Exception {
        var payment = orders.holdToPay(request(buyer, show, 1));

        var second = whileOpen(() -> orders.pay(payment), pay(payment.idempotencyKey(), payment.hold(), 1));

        assertProblem(second, 409, "RequestInProgressProblem");
        assertThat(second.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
    }

    /** With another hold, it waits for the key. */
    @Test
    void saysThatTheSameKeyIsInProgress() throws Exception {
        var payment = orders.holdToPay(request(buyer, show, 1));
        var other = hold(1);

        var second = whileOpen(() -> orders.pay(payment), pay(payment.idempotencyKey(), other, 1));

        assertProblem(second, 409, "RequestInProgressProblem");
        assertThat(orders.statusOf(other)).isEqualTo("ACTIVE");
    }

    @Test
    void showsAnOrderOnlyToItsBuyer() throws Exception {
        var foreign = orders.payFor(request(show, 1));

        assertNotFound(send(get(ORDERS + "/" + foreign.value())));
        assertNotFound(send(get(ORDERS + "/" + UUID.randomUUID())));
        assertThat(page(get(ORDERS)).at("/items")).isEmpty();
    }

    @Test
    void walksThroughThePagesNewestFirst() throws Exception {
        List<String> own = new ArrayList<>();
        for (int order = 0; order < 5; order++) {
            own.add(orders.payFor(request(buyer, show, 1)).value().toString());
            orders.payFor(request(show, 1));
        }
        Collections.reverse(own);

        List<String> found = new ArrayList<>();
        List<Integer> sizes = new ArrayList<>();
        JsonNode page = page(get(ORDERS).param("limit", "2"));
        while (page.has("nextCursor")) {
            sizes.add(page.at("/items").size());
            found.addAll(idsIn(page));
            page = page(get(ORDERS)
                    .param("limit", "2")
                    .param("cursor", page.at("/nextCursor").asString()));
        }
        sizes.add(page.at("/items").size());
        found.addAll(idsIn(page));

        assertThat(sizes).containsExactly(2, 2, 1);
        assertThat(found).containsExactlyElementsOf(own);
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 50})
    void needsOneQueryForAnyNumberOfOrders(int count) throws Exception {
        for (int order = 0; order < count; order++) {
            orders.payFor(request(buyer, show, 1));
        }

        assertThat(page(get(ORDERS).param("limit", "100")).at("/items")).hasSize(count);
        assertThat(SentQueries.count(() -> send(get(ORDERS).param("limit", "100"))))
                .isOne();
    }

    @ParameterizedTest
    @ValueSource(strings = {"next", "", "1-1-1-1-1"})
    void rejectsACursorThatIsNotAnId(String cursor) throws Exception {
        assertInvalid(send(get(ORDERS).param("cursor", cursor)), "cursor");
    }

    @Test
    void aHoldInAnOrderCannotBeReleased() throws Exception {
        var payment = orders.holdToPay(request(buyer, show, 1));
        var order = orders.pay(payment).id();

        assertInUse(payment.hold(), "LOCKED");

        orders.answer(order, OrderMessage.PAYMENT_AUTHORIZED, OrderMessage.PAYMENT_CAPTURED);

        assertInUse(payment.hold(), "SOLD");
    }

    private void assertInUse(HoldId hold, String status) throws Exception {
        var path = "/api/v1/holds/" + hold.value();
        assertProblem(send(delete(path)), 409, "HoldNotActiveProblem");
        var shown = json(send(get(path)));
        snapshot.assertDescribes("HoldDetails", shown);
        assertThat(shown.at("/status").asString()).isEqualTo(status);
    }

    private MockHttpServletResponse whileOpen(Runnable first, MockHttpServletRequestBuilder second) {
        try (var otherConnection = Executors.newSingleThreadExecutor()) {
            return transaction.execute(_ -> {
                first.run();
                try {
                    return otherConnection.submit(() -> send(second)).get(20, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
    }

    private HoldId hold(int quantity) {
        return booking.hold(request(buyer, show, quantity));
    }

    private static MockHttpServletRequestBuilder pay(UUID key, HoldId hold, int attendees) {
        String people = Stream.iterate(1, number -> number + 1)
                .limit(attendees)
                .map("{\"name\": \"Attendee %d\"}"::formatted)
                .collect(Collectors.joining(", ", "[", "]"));
        return post(ORDERS)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"holdId": "%s", "attendees": %s, "paymentToken": "%s"}""".formatted(hold.value(), people, OrderScenario.TOKEN));
    }

    /** @param name in JSON, like the token */
    private static MockHttpServletRequestBuilder payWith(HoldId hold, String name, String token) {
        return post(ORDERS)
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"holdId": "%s", "attendees": [{"name": "%s"}], "paymentToken": "%s"}""".formatted(hold.value(), name, token));
    }

    private JsonNode page(MockHttpServletRequestBuilder request) throws Exception {
        var response = send(request);
        assertThat(response.getStatus()).isEqualTo(200);
        var page = json(response);
        snapshot.assertDescribes("OrderPage", page);
        return page;
    }

    private static List<String> idsIn(JsonNode page) {
        return page.at("/items").findValuesAsString("orderId");
    }

    private static OrderId idOf(JsonNode order) {
        return new OrderId(UUID.fromString(order.at("/orderId").asString()));
    }

    private JsonNode assertOrder(MockHttpServletResponse response, int status) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        var order = json(response);
        snapshot.assertDescribes("OrderDetails", order);
        return order;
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
        return api.perform(request.with(buyer(buyer.value().toString())))
                .andReturn()
                .getResponse();
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return JsonMapper.shared().readTree(response.getContentAsString());
    }
}
