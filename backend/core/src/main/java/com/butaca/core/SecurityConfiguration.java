package com.butaca.core;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import jakarta.servlet.DispatcherType;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.JwkSetUriJwtDecoderBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Who can call each endpoint. The table is the one of docs/architecture/contracts.md. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
class SecurityConfiguration {

    private static final String BUYER = "buyer";
    private static final String ORGANIZER = "organizer";
    private static final String GATE_STAFF = "gate-staff";

    private static final Duration KEYCLOAK_TIMEOUT = Duration.ofSeconds(2);

    @Bean
    SecurityFilterChain api(HttpSecurity http, JsonMapper json) {
        var accounts = new JwtAuthenticationConverter();
        accounts.setJwtGrantedAuthoritiesConverter(SecurityConfiguration::rolesOf);
        var problems = new SecurityProblems(json);
        return http.authorizeHttpRequests(SecurityConfiguration::permissions)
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

    private static void permissions(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry requests) {
        requests
                // The error page of a request that was already rejected. Denying it would turn a 400 into a 401
                .dispatcherTypeMatchers(DispatcherType.ERROR)
                .permitAll()
                .requestMatchers(GET, "/api/v1/shows", "/api/v1/shows/{showId}", "/api/v1/shows/{showId}/availability")
                .permitAll()
                .requestMatchers(POST, "/api/v1/shows", "/api/v1/shows/{showId}/publication")
                .hasRole(ORGANIZER)
                .requestMatchers(PUT, "/api/v1/shows/{showId}/sales-policy")
                .hasRole(ORGANIZER)
                .requestMatchers(POST, "/api/v1/holds", "/api/v1/orders")
                .hasRole(BUYER)
                .requestMatchers(
                        GET,
                        "/api/v1/shows/{showId}/allowance",
                        "/api/v1/holds/{holdId}",
                        "/api/v1/orders",
                        "/api/v1/orders/{orderId}",
                        "/api/v1/tickets",
                        "/api/v1/tickets/{ticketId}/credential")
                .hasRole(BUYER)
                .requestMatchers(DELETE, "/api/v1/holds/{holdId}")
                .hasRole(BUYER)
                .requestMatchers(POST, "/api/v1/check-ins")
                .hasRole(GATE_STAFF)
                .anyRequest()
                .denyAll();
    }

    /** Keycloak lists the roles of an account in {@code realm_access.roles}. */
    static Collection<GrantedAuthority> rolesOf(Jwt token) {
        Map<String, Object> access = token.getClaimAsMap("realm_access");
        if (access == null || !(access.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream()
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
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
