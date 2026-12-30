package com.butaca.web;

import static com.butaca.web.InventedService.account;
import static com.butaca.web.Permissions.anyone;
import static com.butaca.web.Permissions.only;
import static com.butaca.web.Role.ORGANIZER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

@InventedServiceTest
class PermissionsTest {

    private static final List<String> ROLES = List.of("buyer", "organizer", "gate-staff");

    @Autowired
    private MockMvc api;

    @Test
    void anEndpointIsOnlyForItsRole() throws Exception {
        assertThat(status(get("/books"))).isEqualTo(200);
        assertThat(status(get("/loans").with(account("buyer")))).isEqualTo(200);
        assertRejected(403, get("/loans").with(account("organizer")));
        assertRejected(401, get("/loans"));
    }

    @Test
    void anEndpointThatNobodyDeclaresIsRejected() throws Exception {
        for (var path : List.of("/forgotten", "/unknown", "/error")) {
            assertRejected(401, get(path));
            for (var role : ROLES) {
                assertRejected(403, get(path).with(account(role)));
            }
        }
    }

    /** This service does not have it, and the answer says so. The test of core proves the answer of a real one. */
    @Test
    void anyoneCanAskIfAServiceIsReady() throws Exception {
        assertThat(status(get("/actuator/health/readiness"))).isEqualTo(404);
        assertRejected(401, post("/actuator/health/readiness"));
        for (var path : List.of("/actuator", "/actuator/health", "/actuator/health/liveness", "/actuator/env")) {
            assertRejected(401, get(path));
            assertRejected(403, get(path).with(account("organizer")));
        }
    }

    @Test
    void anotherMethodOfADeclaredPathIsRejected() throws Exception {
        assertRejected(401, delete("/books"));
        assertRejected(403, delete("/books").with(account("organizer")));
    }

    /** Another module has a public rule, {@code /books/{bookId}}, that matches it too. */
    @Test
    void aModuleCannotOpenWhatAnotherOneDeclares() throws Exception {
        assertRejected(401, get("/books/drafts"));
        assertRejected(403, get("/books/drafts").with(account("buyer")));
        assertThat(status(get("/books/drafts").with(account("organizer")))).isEqualTo(200);
    }

    /** Spring gives the modules in any order. */
    @Test
    void theOrderOfTheModulesChangesNothing() {
        var open = Permissions.of(anyone(GET, "/books/{bookId}"));
        var closed = Permissions.of(only(ORGANIZER, GET, "/books/drafts"));

        assertThat(aBuyerCanReadTheDrafts(open, closed)).isFalse();
        assertThat(aBuyerCanReadTheDrafts(closed, open)).isFalse();
        assertThat(aBuyerCanReadTheDrafts(open)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/**", "/books/*", "/books/{*rest}", "/book?"})
    void aModuleCannotOpenEverythingAtOnce(String path) {
        assertThatIllegalArgumentException().isThrownBy(() -> anyone(GET, path)).withMessageContaining(path);
    }

    @Test
    void aRuleSaysItsMethod() {
        assertThatNullPointerException().isThrownBy(() -> anyone(null, "/books"));
    }

    private static boolean aBuyerCanReadTheDrafts(Permissions... modules) {
        var buyer = new TestingAuthenticationToken("buyer", "", "ROLE_buyer");
        var request = new RequestAuthorizationContext(new MockHttpServletRequest("GET", "/books/drafts"));
        return new DeclaredPermissions(List.of(modules))
                .authorize(() -> buyer, request)
                .isGranted();
    }

    private int status(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse().getStatus();
    }

    private void assertRejected(int status, MockHttpServletRequestBuilder request) throws Exception {
        var response = api.perform(request).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(response.getHeader("WWW-Authenticate")).startsWith("Bearer");
        assertThat(JsonMapper.shared()
                        .readTree(response.getContentAsString())
                        .path("status")
                        .asInt())
                .isEqualTo(status);
    }
}
