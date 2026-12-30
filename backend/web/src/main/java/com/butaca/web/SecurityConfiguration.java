package com.butaca.web;

import jakarta.servlet.DispatcherType;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.JwkSetUriJwtDecoderBuilderCustomizer;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Validates the token of each request, and applies the {@link Permissions} that the modules declare. */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

    private static final Duration KEYCLOAK_TIMEOUT = Duration.ofSeconds(2);

    @Bean
    SecurityFilterChain api(
            HttpSecurity http,
            JsonMapper json,
            ObjectProvider<Permissions> modules,
            OAuth2ResourceServerProperties properties) {
        requireAudience(properties);
        var accounts = new JwtAuthenticationConverter();
        accounts.setJwtGrantedAuthoritiesConverter(Role::authoritiesOf);
        var problems = new SecurityProblems(json);
        var declared = new DeclaredPermissions(modules.stream().toList());
        return http.authorizeHttpRequests(requests -> requests
                        // The error page of a request that was already rejected. Denying it would turn a 400
                        // into a 401
                        .dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .anyRequest()
                        .access(declared))
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(accounts))
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF abuses credentials that the browser sends on its own, such as cookies. This API
                // only accepts a token that our page adds to each request
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }

    /** For the check of the container, which has no account. The rest of Actuator stays closed. */
    @Bean
    Permissions readinessCheck() {
        return Permissions.of(Permissions.anyone(HttpMethod.GET, "/actuator/health/readiness"));
    }

    /** Without one, Spring Boot starts and accepts the tokens that Keycloak gives for any other API. */
    private static void requireAudience(OAuth2ResourceServerProperties properties) {
        if (properties.getJwt().getAudiences().isEmpty()) {
            throw new IllegalStateException(
                    "spring.security.oauth2.resourceserver.jwt.audiences is not set, so tokens for another API would be accepted");
        }
    }

    /**
     * The library waits up to 30 seconds, and the requests that need the keys wait in line. Its only
     * way to change that takes a {@code RestOperations}, whose one implementation is deprecated.
     */
    @Bean
    @SuppressWarnings("removal")
    JwkSetUriJwtDecoderBuilderCustomizer keycloakTimeouts() {
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(KEYCLOAK_TIMEOUT);
        requests.setReadTimeout(KEYCLOAK_TIMEOUT);
        return decoder -> decoder.restOperations(new RestTemplate(requests));
    }
}
