package com.butaca.core;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.Accounts.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class ApiErrorHandlerTest {

    private static final String ACCOUNT = "9c2d1b7a-3e4f-4a86-8b1e-2d7c9e5f7a02";

    /** Without the permissions of the application, which answer before the error handler. */
    private final MockMvc failing = MockMvcBuilders.standaloneSetup(new FailingController())
            .setControllerAdvice(new ApiErrorHandler())
            .build();

    @Autowired
    private MockMvc api;

    @Test
    void listsTheInvalidFieldsInEnglish() throws Exception {
        JsonNode problem = problem(422, createShow("{\"title\": \" \"}").header("Accept-Language", "es"));

        new OpenApiSnapshot().assertDescribes("ValidationProblem", problem);
        assertThat(problem.at("/type").asString()).isEqualTo("/problems/validation-failed");
        assertThat(problem.at("/errors").findValuesAsString("field"))
                .containsExactly(
                        "currency",
                        "generalAdmissionSections",
                        "numberedSections",
                        "salesPolicy",
                        "startsAt",
                        "title",
                        "venue");
        assertThat(problem.at("/errors").findValuesAsString("message")).contains("must not be blank");
    }

    /** Validation reports the errors in a random order, so a single attempt could pass by luck. */
    @RepeatedTest(20)
    void keepsTheOrderOfTheErrorsOfAField() throws Exception {
        JsonNode problem = problem(422, createShow("{\"title\": \"" + " ".repeat(201) + "\"}"));

        assertThat(problem.at("/errors")
                        .valueStream()
                        .filter(error -> error.path("field").asString().equals("title"))
                        .map(error -> error.path("message").asString()))
                .containsExactly("must not be blank", "size must be between 0 and 200");
    }

    @Test
    void namesTheInvalidParameter() throws Exception {
        JsonNode problem = problem(422, get("/api/v1/shows").param("limit", "101"));

        new OpenApiSnapshot().assertDescribes("ValidationProblem", problem);
        assertThat(problem.at("/errors").findValuesAsString("field")).containsExactly("limit");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/holds", "/api/v1/orders"})
    void namesTheMissingHeader(String path) throws Exception {
        for (var request : List.of(post(path), post(path).header("Idempotency-Key", " "))) {
            JsonNode problem = problem(422, request.with(buyer(ACCOUNT)));

            new OpenApiSnapshot().assertDescribes("ValidationProblem", problem);
            assertThat(problem.at("/errors").findValuesAsString("field")).containsExactly("Idempotency-Key");
        }
    }

    @Test
    void answersWithAGenericProblemWhenTheRequestCannotBeRead() throws Exception {
        assertGeneric(problem(400, createShow("{")));
        assertGeneric(problem(400, get("/api/v1/shows/not-an-id")));
        assertGeneric(problem(400, post("/api/v1/orders").with(buyer(ACCOUNT)).header("Idempotency-Key", "not-an-id")));
    }

    /** Whoever has no permission does not learn which addresses exist. */
    @Test
    void hidesAnUnknownAddress() throws Exception {
        assertGeneric(problem(401, get("/api/v1/unknown")));
        assertGeneric(problem(403, get("/api/v1/unknown").with(buyer(ACCOUNT))));
    }

    @Test
    void answersWithAGenericProblemWhenNothingIsFound() throws Exception {
        var response = failing.perform(get("/unknown")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(404);
        assertGeneric(read(response));
    }

    @Test
    void neverExplainsAnUnexpectedError() throws Exception {
        var response = failing.perform(get("/failure")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString()).doesNotContain("internal detail", "Exception");
        assertGeneric(read(response));
    }

    private static void assertGeneric(JsonNode problem) {
        new OpenApiSnapshot().assertDescribes("ProblemDetail", problem);
        assertThat(problem.has("type")).isFalse();
    }

    private JsonNode problem(int expectedStatus, RequestBuilder request) throws Exception {
        var response = api.perform(request).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(expectedStatus);
        return read(response);
    }

    private static JsonNode read(MockHttpServletResponse response) throws Exception {
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        return JsonMapper.shared().readTree(response.getContentAsString());
    }

    private static MockHttpServletRequestBuilder createShow(String body) {
        return post("/api/v1/shows")
                .with(organizer(ACCOUNT))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    /** The application does not find it, because it is inside a test. */
    @RestController
    static class FailingController {

        @GetMapping("/failure")
        void fail() {
            throw new IllegalStateException("internal detail");
        }
    }
}
