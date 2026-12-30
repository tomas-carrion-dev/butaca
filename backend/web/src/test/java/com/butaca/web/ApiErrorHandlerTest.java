package com.butaca.web;

import static com.butaca.web.InventedService.account;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@InventedServiceTest
class ApiErrorHandlerTest {

    @Autowired
    private MockMvc api;

    /** Validation reports the errors in a random order, so a single attempt could pass by luck. */
    @RepeatedTest(20)
    void listsTheInvalidFieldsInOrder() throws Exception {
        JsonNode problem = problem(
                422, createBook("{\"title\": \"" + " ".repeat(6) + "\"}").header("Idempotency-Key", "a"));

        assertThat(problem).isEqualTo(JsonMapper.shared().readTree("""
                {"type": "/problems/validation-failed", "title": "Validation failed", "status": 422, "errors": [
                  {"field": "author", "message": "must not be blank"},
                  {"field": "title", "message": "must not be blank"},
                  {"field": "title", "message": "size must be between 0 and 5"}]}
                """));
    }

    @Test
    void namesTheInvalidParameter() throws Exception {
        assertThat(fields(problem(422, get("/books").param("limit", "101")))).containsExactly("limit");
    }

    @Test
    void namesTheMissingHeader() throws Exception {
        assertThat(fields(problem(422, createBook("{\"title\": \"a\", \"author\": \"b\"}"))))
                .containsExactly("Idempotency-Key");
    }

    @Test
    void answersWithAGenericProblemWhenTheRequestCannotBeRead() throws Exception {
        assertGeneric(problem(400, createBook("{").header("Idempotency-Key", "a")));
        assertGeneric(problem(400, get("/books").param("limit", "many")));
        assertGeneric(problem(400, get("/cookie")));
    }

    /** Without the permissions, which answer before the error handler. */
    @Test
    void answersWithAGenericProblemWhenNothingIsFound() throws Exception {
        var open = MockMvcBuilders.standaloneSetup(new InventedService.Endpoints())
                .setControllerAdvice(new ApiErrorHandler())
                .build();

        assertGeneric(problem(open, 404, get("/unknown")));
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void anUnexpectedErrorIsOnlyExplainedInTheLogs(CapturedOutput output) throws Exception {
        JsonNode problem = problem(500, get("/failure"));

        assertGeneric(problem);
        assertThat(problem.toString()).doesNotContain("internal detail", "Exception");
        assertThat(output.getAll()).contains("internal detail");
    }

    private static void assertGeneric(JsonNode problem) {
        assertThat(problem.propertyNames()).contains("status", "title").doesNotContain("type", "errors");
    }

    private static List<String> fields(JsonNode problem) {
        return problem.at("/errors").findValuesAsString("field");
    }

    private JsonNode problem(int expectedStatus, RequestBuilder request) throws Exception {
        return problem(api, expectedStatus, request);
    }

    private static JsonNode problem(MockMvc service, int expectedStatus, RequestBuilder request) throws Exception {
        var response = service.perform(request).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(expectedStatus);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        return JsonMapper.shared().readTree(response.getContentAsString());
    }

    private static MockHttpServletRequestBuilder createBook(String body) {
        return post("/books")
                .with(account("organizer"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }
}
