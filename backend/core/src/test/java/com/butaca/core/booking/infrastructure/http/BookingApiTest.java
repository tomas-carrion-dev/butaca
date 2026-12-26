package com.butaca.core.booking.infrastructure.http;

import static com.butaca.core.Accounts.buyer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.butaca.core.PostgresTestConfiguration;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class BookingApiTest {

    private static final String BUYER = "5b0f6f0e-6d0b-4c53-9d53-0f6a5c1f7a01";
    private static final String ID = "00000000-0000-0000-0000-000000000001";
    private static final String SHOW = "/api/v1/shows/" + ID;
    private static final String HOLD = "/api/v1/holds/" + ID;
    private static final String SECTION = "\"showId\": \"" + ID + "\", \"sectionId\": \"" + ID + "\"";
    private static final String ORDER = """
            {"holdId": "%s", "attendees": [{"name": "Example Person"}], "paymentToken": "example-token"}""".formatted(ID);

    @Autowired
    private MockMvc api;

    @Test
    void availabilityIsPublic() throws Exception {
        assertThat(send(get(SHOW + "/availability")).getStatus()).isEqualTo(404);
    }

    static Stream<Arguments> buyerRequests() {
        return Stream.of(
                arguments(404, get(SHOW + "/allowance")),
                arguments(404, placeHold(SECTION, "\"quantity\": 100")),
                arguments(404, placeHold(SECTION, "\"seatIds\": " + seats(100))),
                arguments(404, get(HOLD)),
                arguments(404, delete(HOLD)),
                arguments(404, startOrder(ORDER)),
                arguments(404, get("/api/v1/orders/" + ID)),
                arguments(200, get("/api/v1/orders")),
                arguments(200, get("/api/v1/orders?cursor=" + ID + "&limit=100")));
    }

    @ParameterizedTest
    @MethodSource("buyerRequests")
    void buyersNeedAnAccount(int status, MockHttpServletRequestBuilder request) throws Exception {
        assertThat(send(request).getStatus()).isEqualTo(401);
        assertThat(send(request.with(buyer(BUYER))).getStatus()).isEqualTo(status);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "quantity   | \"quantity\": 0",
                "quantity   | \"quantity\": 101",
                "quantity   | \"quantity\": null",
                "quantity   | \"quantity\": 1, \"seatIds\": [\"" + ID + "\"]",
                "seatIds    | \"seatIds\": []",
                "seatIds    | \"seatIds\": [\"" + ID + "\", \"" + ID + "\"]",
                "seatIds[0] | \"seatIds\": [null]",
            })
    void rejectsAHoldWithInvalidPlaces(String field, String places) throws Exception {
        assertRejected(placeHold(SECTION, places), field);
    }

    @Test
    void limitsTheSeatsOfAHold() throws Exception {
        assertRejected(placeHold(SECTION, "\"seatIds\": " + seats(101)), "seatIds");
    }

    @Test
    void rejectsAHoldWithoutShowAndSection() throws Exception {
        assertRejected(placeHold("\"showId\": null", "\"quantity\": 1"), "sectionId", "showId");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "holdId            | '\"" + ID + "\"'               | null",
                "attendees         | '[{\"name\": \"Example Person\"}]' | null",
                "attendees         | '[{\"name\": \"Example Person\"}]' | []",
                "attendees[0]      | '{\"name\": \"Example Person\"}'   | null",
                "attendees[0].name | Example Person                 | ' '",
                "paymentToken      | example-token                  | ' '",
            })
    void rejectsAnOrderWithAnInvalidField(String field, String valid, String invalid) throws Exception {
        assertThat(ORDER).contains(valid);

        assertRejected(startOrder(ORDER.replace(valid, invalid)), field);
    }

    @Test
    void limitsTheSizeOfAnOrder() throws Exception {
        String person = "{\"name\": \"Example Person\"}";
        String crowd = Stream.generate(() -> person).limit(101).collect(Collectors.joining(","));

        assertRejected(startOrder(ORDER.replace(person, crowd)), "attendees");
        assertRejected(startOrder(ORDER.replace("Example Person", "x".repeat(201))), "attendees[0].name");
        assertRejected(startOrder(ORDER.replace("example-token", "x".repeat(201))), "paymentToken");
    }

    @Test
    void limitsAPageOfOrders() throws Exception {
        assertRejected(get("/api/v1/orders").param("limit", "101"), "limit");
        assertRejected(get("/api/v1/orders").param("limit", "0"), "limit");
        assertRejected(get("/api/v1/orders").param("cursor", "x".repeat(201)), "cursor");
    }

    private void assertRejected(MockHttpServletRequestBuilder request, String... fields) throws Exception {
        var response = send(request.with(buyer(BUYER)));

        assertThat(response.getStatus()).isEqualTo(422);
        assertThat(JsonMapper.shared()
                        .readTree(response.getContentAsString())
                        .at("/errors")
                        .findValuesAsString("field"))
                .containsExactly(fields);
    }

    private static String seats(int count) {
        return IntStream.range(0, count)
                .mapToObj(number -> "\"" + new UUID(0, number) + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }

    private static MockHttpServletRequestBuilder placeHold(String section, String places) {
        return withKey(post("/api/v1/holds"), "{" + section + ", " + places + "}");
    }

    private static MockHttpServletRequestBuilder startOrder(String body) {
        return withKey(post("/api/v1/orders"), body);
    }

    private static MockHttpServletRequestBuilder withKey(MockHttpServletRequestBuilder request, String body) {
        return request.header("Idempotency-Key", ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse();
    }
}
