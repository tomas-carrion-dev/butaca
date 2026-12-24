package com.butaca.core.ticketing.infrastructure.http;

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
        assertThat(send(get(path).principal(() -> BUYER)).getStatus()).isEqualTo(501);
    }

    @Test
    void nobodyKeepsACopyOfACredential() throws Exception {
        var response = send(get(CREDENTIAL).principal(() -> BUYER));

        assertThat(response.getHeaders("Cache-Control")).containsExactly("no-store");
    }

    @Test
    void limitsAPageOfTickets() throws Exception {
        assertRejected(get("/api/v1/tickets").param("limit", "101"), "limit");
        assertRejected(get("/api/v1/tickets").param("limit", "0"), "limit");
        assertRejected(get("/api/v1/tickets").param("cursor", "x".repeat(201)), "cursor");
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
        var response = send(request.principal(() -> BUYER));

        assertThat(response.getStatus()).isEqualTo(422);
        assertThat(JsonMapper.shared()
                        .readTree(response.getContentAsString())
                        .at("/errors")
                        .findValuesAsString("field"))
                .containsExactly(field);
    }

    private static MockHttpServletRequestBuilder checkIn(String body) {
        return post("/api/v1/check-ins").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse();
    }
}
