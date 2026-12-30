package com.butaca.web;

import static com.butaca.web.InventedService.account;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

/** What a service gets when it only adds the dependency. */
class WebAutoConfigurationTest {

    @Nested
    @InventedServiceTest
    class WithAnApi {

        /** Also with {@code AfterSpringAutoConfiguration}, which takes the ones of Spring Boot earlier. */
        @Test
        void theSecurityAndTheErrorPageAreNotTheOnesOfSpring(@Autowired ApplicationContext service) {
            assertThat(service.getBeansOfType(SecurityFilterChain.class)).containsOnlyKeys("api");
            assertThat(service.getBeansOfType(ErrorController.class).values())
                    .singleElement()
                    .isInstanceOf(ErrorPage.class);
        }
    }

    @Nested
    @SpringBootTest(classes = NothingDeclared.class)
    @AutoConfigureMockMvc
    class WithoutPermissions {

        @Test
        void startsAndRejectsEverything(@Autowired MockMvc api) throws Exception {
            for (var path : new String[] {"/books", "/loans", "/unknown"}) {
                assertThat(api.perform(get(path)).andReturn().getResponse().getStatus())
                        .isEqualTo(401);
                for (var role : Role.values()) {
                    var name = role.authority().replace("ROLE_", "");
                    assertThat(api.perform(get(path).with(account(name)))
                                    .andReturn()
                                    .getResponse()
                                    .getStatus())
                            .isEqualTo(403);
                }
            }
        }
    }

    @Test
    void aServiceThatDoesNotSayItsAudienceDoesNotStart() {
        var service = new SpringApplicationBuilder(NothingDeclared.class);

        assertThatThrownBy(
                        () -> service.run("--server.port=0", "--spring.security.oauth2.resourceserver.jwt.audiences="))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .rootCause()
                .hasMessageContaining("audiences is not set");
    }

    /** Such as Payments, which only has messages. */
    @Test
    void aServiceWithoutAnApiStartsAndIgnoresIt() {
        try (var service = new SpringApplicationBuilder(NothingDeclared.class)
                .web(WebApplicationType.NONE)
                .run()) {
            assertThat(service.isRunning()).isTrue();
            assertThat(service.getBeansOfType(WebAutoConfiguration.class)).isEmpty();
            assertThat(service.getBeansOfType(SecurityFilterChain.class)).isEmpty();
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(InventedService.Endpoints.class)
    static class NothingDeclared {}
}
