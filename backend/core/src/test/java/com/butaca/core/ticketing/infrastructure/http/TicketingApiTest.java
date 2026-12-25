package com.butaca.core.ticketing.infrastructure.http;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.Accounts.gateStaff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.butaca.core.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
class TicketingApiTest {

    private static final String BUYER = "5b0f6f0e-6d0b-4c53-9d53-0f6a5c1f7a01";
    private static final String GATE_STAFF = "e7a4c3d2-1f5b-4b9c-a6d8-7b3e1c8f7a03";
    private static final String CREDENTIAL = "/api/v1/tickets/00000000-0000-0000-0000-000000000001/credential";
    private static final String CHECK_IN = """
            {
              "showId": "00000000-0000-0000-0000-000000000002",
              "deviceId": "00000000-0000-0000-0000-000000000003",
              "credential": "example-credential"
            }""";

    @Autowired
    private MockMvc api;

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/tickets", "/api/v1/tickets?cursor=next&limit=100", CREDENTIAL})
    void buyersNeedAnAccount(String path) throws Exception {
        assertThat(send(get(path)).getStatus()).isEqualTo(401);
        assertThat(send(get(path).with(buyer(BUYER))).getStatus()).isEqualTo(501);
    }

    @Test
    void nobodyKeepsACopyOfACredential() throws Exception {
        var response = send(get(CREDENTIAL).with(buyer(BUYER)));

        assertThat(response.getHeaders("Cache-Control")).containsExactly("no-store");
    }

    @Test
    void limitsAPageOfTickets() throws Exception {
        assertRejected(listTickets().param("limit", "101"), "limit");
        assertRejected(listTickets().param("limit", "0"), "limit");
        assertRejected(listTickets().param("cursor", "x".repeat(201)), "cursor");
    }

    @ParameterizedTest
    @CsvSource({
        "showId,     \"00000000-0000-0000-0000-000000000002\", null",
        "deviceId,   \"00000000-0000-0000-0000-000000000003\", null",
        "credential, example-credential,                       ' '",
    })
    void rejectsACheckInWithAnInvalidField(String field, String valid, String invalid) throws Exception {
        assertThat(CHECK_IN).contains(valid);

        assertRejected(checkIn(CHECK_IN.replace(valid, invalid)), field);
    }

    @Test
    void acceptsAnythingThatAQrCodeCanHold() throws Exception {
        String longest = CHECK_IN.replace("example-credential", "1".repeat(7_089));

        assertThat(send(checkIn(longest)).getStatus()).isEqualTo(501);
        assertRejected(checkIn(longest.replace("111\"", "1111\"")), "credential");
    }

    private void assertRejected(MockHttpServletRequestBuilder request, String field) throws Exception {
        var response = send(request);

        assertThat(response.getStatus()).isEqualTo(422);
        assertThat(JsonMapper.shared()
                        .readTree(response.getContentAsString())
                        .at("/errors")
                        .findValuesAsString("field"))
                .containsExactly(field);
    }

    private static MockHttpServletRequestBuilder listTickets() {
        return get("/api/v1/tickets").with(buyer(BUYER));
    }

    private static MockHttpServletRequestBuilder checkIn(String body) {
        return post("/api/v1/check-ins")
                .with(gateStaff(GATE_STAFF))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse();
    }
}
