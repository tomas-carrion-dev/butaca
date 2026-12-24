package com.butaca.core.catalog.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class ShowControllerTest {

    private static final String ORGANIZER = "9c2d1b7a-3e4f-4a86-8b1e-2d7c9e5f7a02";
    private static final String SHOW = "/api/v1/shows/00000000-0000-0000-0000-000000000001";
    private static final String POLICY = """
            {"salesOpenAt": "2027-02-01T10:00:00Z", "maxTicketsPerBuyer": 4}""";
    private static final String NEW_SHOW = """
            {
              "title": "Example Show",
              "venue": "Example Hall",
              "startsAt": "2027-03-20T21:00:00Z",
              "currency": "EUR",
              "salesPolicy": %s,
              "numberedSections": [
                {"name": "Stalls", "priceMinorUnits": 4500, "rows": [{"label": "A", "seatCount": 12}]}
              ],
              "generalAdmissionSections": [{"name": "Floor", "priceMinorUnits": 3000, "capacity": 500}]
            }""".formatted(POLICY);

    @Autowired
    private MockMvc api;

    @ParameterizedTest
    @CsvSource({"/api/v1/shows", "/api/v1/shows?search=example&cursor=next&limit=100", SHOW})
    void theCatalogIsPublic(String path) throws Exception {
        assertThat(send(get(path)).getStatus()).isEqualTo(501);
    }

    static Stream<MockHttpServletRequestBuilder> organizerRequests() {
        return Stream.of(
                withBody(post("/api/v1/shows"), NEW_SHOW),
                withBody(put(SHOW + "/sales-policy"), POLICY),
                post(SHOW + "/publication"));
    }

    @ParameterizedTest
    @MethodSource("organizerRequests")
    void organizersNeedAnAccount(MockHttpServletRequestBuilder request) throws Exception {
        assertThat(send(request).getStatus()).isEqualTo(401);
        assertThat(send(request.principal(() -> ORGANIZER)).getStatus()).isEqualTo(501);
    }

    /** Spring would fill the identifier from this parameter, and anyone could act as another person. */
    @Test
    void ignoresAnAccountSentByTheClient() throws Exception {
        var request = post(SHOW + "/publication").param("value", ORGANIZER);

        assertThat(send(request).getStatus()).isEqualTo(401);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "title                                | Example Show    | ' '",
                "venue                                | Example Hall    | ''",
                "salesPolicy.maxTicketsPerBuyer       | : 4}            | : 0}",
                "numberedSections[0].name             | Stalls          | ' '",
                "numberedSections[0].priceMinorUnits  | 4500            | 0",
                "numberedSections[0].rows[0].label    | 'l\": \"A\"' | 'l\": \" \"'",
                "numberedSections[0].rows[0].seatCount| : 12}           | : 101}",
                "numberedSections[0].rows             | '[{\"label\": \"A\", \"seatCount\": 12}]' | []",
                "generalAdmissionSections[0].capacity | : 500}          | : 0}",
            })
    void rejectsAShowWithAnInvalidField(String field, String valid, String invalid) throws Exception {
        assertThat(NEW_SHOW).contains(valid);

        var response = send(withBody(post("/api/v1/shows"), NEW_SHOW.replace(valid, invalid))
                .principal(() -> ORGANIZER));

        assertThat(response.getStatus()).isEqualTo(422);
        assertThat(response.getContentAsString()).contains("\"field\":\"" + field + "\"");
    }

    @Test
    void rejectsAnUnknownCurrency() throws Exception {
        var request = withBody(post("/api/v1/shows"), NEW_SHOW.replace("EUR", "ABC"));

        assertThat(send(request.principal(() -> ORGANIZER)).getStatus()).isEqualTo(400);
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder withBody(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
