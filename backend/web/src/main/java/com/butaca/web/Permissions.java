package com.butaca.web;

import static java.util.Objects.requireNonNull;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.SingleResultAuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * Who can call the endpoints of a module. Each module declares its own in a bean of this type, and a request
 * has to meet every rule that matches it, so no module can open what another one declares.
 *
 * <pre>{@code
 * Permissions.of(anyone(GET, "/api/v1/shows"), only(ORGANIZER, POST, "/api/v1/shows"))
 * }</pre>
 */
public final class Permissions {

    private final List<Rule> rules;

    private Permissions(List<Rule> rules) {
        this.rules = rules;
    }

    public static Permissions of(Rule... rules) {
        return new Permissions(List.of(rules));
    }

    /** Also without an account. */
    public static Rule anyone(HttpMethod method, String path, String... morePaths) {
        return new Rule(matchers(method, path, morePaths), SingleResultAuthorizationManager.permitAll());
    }

    public static Rule only(Role role, HttpMethod method, String path, String... morePaths) {
        return new Rule(
                matchers(method, path, morePaths), AuthorityAuthorizationManager.hasAuthority(role.authority()));
    }

    private static List<PathPatternRequestMatcher> matchers(HttpMethod method, String path, String... morePaths) {
        // For Spring, null means every method
        requireNonNull(method);
        return Stream.concat(Stream.of(path), Stream.of(morePaths))
                .map(each -> PathPatternRequestMatcher.pathPattern(method, withoutWildcards(each)))
                .toList();
    }

    /** With one, a module would also open the endpoints that nobody has declared. */
    private static String withoutWildcards(String path) {
        if (path.contains("*") || path.contains("?")) {
            throw new IllegalArgumentException("A permission names each endpoint, without wildcards: " + path);
        }
        return path;
    }

    Stream<Rule> rules() {
        return rules.stream();
    }

    /** One line of the table. Create it with {@link #anyone} or {@link #only}. */
    public static final class Rule {

        private final List<PathPatternRequestMatcher> endpoints;
        private final AuthorizationManager<RequestAuthorizationContext> allowed;

        private Rule(
                List<PathPatternRequestMatcher> endpoints, AuthorizationManager<RequestAuthorizationContext> allowed) {
            this.endpoints = endpoints;
            this.allowed = allowed;
        }

        boolean matches(RequestAuthorizationContext request) {
            return endpoints.stream().anyMatch(endpoint -> endpoint.matches(request.getRequest()));
        }

        boolean allows(Supplier<? extends Authentication> account, RequestAuthorizationContext request) {
            AuthorizationResult result = allowed.authorize(account, request);
            return result != null && result.isGranted();
        }
    }
}
