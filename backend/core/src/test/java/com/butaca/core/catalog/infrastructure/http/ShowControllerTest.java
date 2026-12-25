package com.butaca.core.catalog.infrastructure.http;

import static com.butaca.core.Accounts.organizer;
import static java.util.Collections.nCopies;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.butaca.core.PostgresTestConfiguration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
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
        assertThat(send(request.with(organizer(ORGANIZER))).getStatus()).isEqualTo(501);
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
                "currency                             | '\"EUR\"'       | null",
                "numberedSections[0].rows             | '[{\"label\": \"A\", \"seatCount\": 12}]' | null",
                "numberedSections[0].rows[0]          | '{\"label\": \"A\", \"seatCount\": 12}' | null",
                "numberedSections[0].rows[0].seatCount| : 12}           | : null}",
                "generalAdmissionSections[0].capacity | : 500}          | : 0}",
            })
    void rejectsAShowWithAnInvalidField(String field, String valid, String invalid) throws Exception {
        assertThat(NEW_SHOW).contains(valid);

        assertRejected(NEW_SHOW.replace(valid, invalid), field);
    }

    @Test
    void rejectsACurrencyThatIsNotMoney() throws Exception {
        assertRejected(NEW_SHOW.replace("EUR", "XXX"), "currency");
    }

    @Test
    void rejectsAShowWithoutSections() throws Exception {
        assertRejected(withoutSections(), "numberedSections");
    }

    @Test
    void listsEveryProblemOfTheWholeShowAtOnce() throws Exception {
        String show = withoutSections().replace("EUR", "XXX");

        assertRejected(show, "currency");
        assertRejected(show, "numberedSections");
    }

    @Test
    void limitsTheSeatsOfTheWholeShow() throws Exception {
        String row = "{\"label\": \"A\", \"seatCount\": 100}";
        String largest = NEW_SHOW.replace("{\"label\": \"A\", \"seatCount\": 12}", String.join(",", nCopies(50, row)));
        String section =
                "{\"name\": \"Box\", \"priceMinorUnits\": 1, \"rows\": [{\"label\": \"A\", \"seatCount\": 1}]},";
        String tooLarge = largest.replace("\"numberedSections\": [", "\"numberedSections\": [" + section);

        assertThat(send(createShow(largest)).getStatus()).isEqualTo(501);
        assertRejected(tooLarge, "numberedSections");
    }

    @Test
    void rejectsAnUnknownCurrency() throws Exception {
        assertThat(send(createShow(NEW_SHOW.replace("EUR", "ABC"))).getStatus()).isEqualTo(400);
    }

    private void assertRejected(String show, String field) throws Exception {
        var response = send(createShow(show));

        assertThat(response.getStatus()).isEqualTo(422);
        assertThat(response.getContentAsString()).contains("\"field\":\"" + field + "\"");
    }

    private static String withoutSections() {
        return NEW_SHOW.replaceAll("(?s)\"numberedSections.*", "")
                + "\"numberedSections\": [], \"generalAdmissionSections\": []}";
    }

    private static MockHttpServletRequestBuilder createShow(String body) {
        return withBody(post("/api/v1/shows"), body).with(organizer(ORGANIZER));
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder withBody(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
