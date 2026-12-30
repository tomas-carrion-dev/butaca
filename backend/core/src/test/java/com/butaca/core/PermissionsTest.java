package com.butaca.core;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.Accounts.gateStaff;
import static com.butaca.core.Accounts.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;

/** Walks through every endpoint that Spring has registered. */
@SpringBootTest(properties = "springdoc.api-docs.enabled=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class PermissionsTest {

    private static final String ID = "00000000-0000-0000-0000-000000000001";

    private static final Set<String> ANYONE = Set.of("nobody", "buyer", "organizer", "gate-staff");
    private static final Set<String> NOBODY = Set.of();

    private static final Map<String, RequestPostProcessor> ACCOUNTS = Map.of(
            "nobody", request -> request,
            "buyer", buyer(ID),
            "organizer", organizer(ID),
            "gate-staff", gateStaff(ID));

    /** The table of docs/architecture/contracts.md. A new endpoint must be added here by hand. */
    static final Map<String, Set<String>> ALLOWED = Map.ofEntries(
            Map.entry("GET /api/v1/shows", ANYONE),
            Map.entry("GET /api/v1/shows/{showId}", ANYONE),
            Map.entry("POST /api/v1/shows", Set.of("organizer")),
            Map.entry("PUT /api/v1/shows/{showId}/sales-policy", Set.of("organizer")),
            Map.entry("POST /api/v1/shows/{showId}/publication", Set.of("organizer")),
            Map.entry("GET /api/v1/shows/{showId}/availability", ANYONE),
            Map.entry("GET /api/v1/shows/{showId}/allowance", Set.of("buyer")),
            Map.entry("POST /api/v1/holds", Set.of("buyer")),
            Map.entry("GET /api/v1/holds/{holdId}", Set.of("buyer")),
            Map.entry("DELETE /api/v1/holds/{holdId}", Set.of("buyer")),
            Map.entry("POST /api/v1/orders", Set.of("buyer")),
            Map.entry("GET /api/v1/orders/{orderId}", Set.of("buyer")),
            Map.entry("GET /api/v1/orders", Set.of("buyer")),
            Map.entry("GET /api/v1/tickets", Set.of("buyer")),
            Map.entry("GET /api/v1/tickets/{ticketId}/credential", Set.of("buyer")),
            Map.entry("POST /api/v1/check-ins", Set.of("gate-staff")),
            // The page for errors outside the controllers. It is only for the server, never for a client
            Map.entry("GET /error", NOBODY));

    static final Set<String> ENDPOINTS = ALLOWED.keySet();

    @Autowired
    private MockMvc api;

    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    @Test
    void everyEndpointHasARule() {
        assertThat(registeredEndpoints()).isEqualTo(new TreeSet<>(ENDPOINTS));
    }

    @ParameterizedTest
    @FieldSource("ENDPOINTS")
    void onlyItsRolesCanUseAnEndpoint(String endpoint) throws Exception {
        assertThat(whoCanUse(endpoint)).isEqualTo(ALLOWED.get(endpoint));
    }

    /** They are not in the table, because Spring registers them in another place. */
    @Test
    void onlyTheReadinessOfActuatorIsOpen() throws Exception {
        assertThat(whoCanUse("GET /actuator/health/readiness")).isEqualTo(ANYONE);
        for (var closed : List.of(
                "POST /actuator/health/readiness",
                "GET /actuator",
                "GET /actuator/env",
                "GET /actuator/health",
                "GET /actuator/health/db",
                "GET /actuator/health/liveness",
                "GET /actuator/health/readiness/db")) {
            assertThat(whoCanUse(closed)).as(closed).isEqualTo(NOBODY);
        }
    }

    /** What happens when someone adds an endpoint and forgets its rule. */
    @Test
    void anEndpointWithoutARuleIsDeniedAndNoticed() throws Exception {
        var forgotten = RequestMappingInfo.paths("/api/v1/forgotten")
                .methods(RequestMethod.GET)
                .options(requestMappingHandlerMapping.getBuilderConfiguration())
                .build();
        requestMappingHandlerMapping.registerMapping(
                forgotten, new ForgottenController(), ForgottenController.class.getDeclaredMethod("answer"));
        try {
            assertThat(registeredEndpoints()).contains("GET /api/v1/forgotten").isNotEqualTo(new TreeSet<>(ENDPOINTS));
            assertThat(whoCanUse("GET /api/v1/forgotten")).isEmpty();
        } finally {
            requestMappingHandlerMapping.unregisterMapping(forgotten);
        }
    }

    private Set<String> registeredEndpoints() {
        return requestMappingHandlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(PermissionsTest::describe)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    /** A mapping without a method answers to all of them, so one is enough to try it. */
    private static Stream<String> describe(RequestMappingInfo mapping) {
        var methods = mapping.getMethodsCondition().getMethods();
        return mapping.getPatternValues().stream()
                .flatMap(path -> (methods.isEmpty() ? Set.of(RequestMethod.GET) : methods)
                        .stream().map(method -> method + " " + path));
    }

    /** Whoever is rejected must get the right answer: 401 without an account and 403 with another role. */
    private Set<String> whoCanUse(String endpoint) throws Exception {
        var allowed = new HashSet<String>();
        for (var account : ACCOUNTS.entrySet()) {
            var response = send(endpoint, account.getValue());
            if (response.getStatus() == 401 || response.getStatus() == 403) {
                assertThat(response.getStatus()).isEqualTo(account.getKey().equals("nobody") ? 401 : 403);
                assertIsAProblem(response);
            } else {
                allowed.add(account.getKey());
            }
        }
        return allowed;
    }

    private static void assertIsAProblem(MockHttpServletResponse response) throws Exception {
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(response.getHeader("WWW-Authenticate")).startsWith("Bearer");
        var problem = JsonMapper.shared().readTree(response.getContentAsString());
        new OpenApiSnapshot().assertDescribes("ProblemDetail", problem);
        assertThat(problem.path("status").asInt()).isEqualTo(response.getStatus());
        assertThat(problem.has("type")).isFalse();
    }

    private MockHttpServletResponse send(String endpoint, RequestPostProcessor account) throws Exception {
        String[] methodAndPath = endpoint.replaceAll("\\{\\w+}", ID).split(" ");
        return api.perform(request(HttpMethod.valueOf(methodAndPath[0]), methodAndPath[1])
                        .with(account))
                .andReturn()
                .getResponse();
    }

    static class ForgottenController {

        String answer() {
            return "forgotten";
        }
    }
}
