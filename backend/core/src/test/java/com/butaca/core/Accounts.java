package com.butaca.core;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.butaca.web.Role;
import java.util.List;
import java.util.Map;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Accounts for the HTTP tests, as Keycloak describes them. Use them with {@code request.with(...)}. */
public final class Accounts {

    private Accounts() {}

    public static RequestPostProcessor buyer(String id) {
        return account(id, "buyer");
    }

    public static RequestPostProcessor organizer(String id) {
        return account(id, "organizer");
    }

    public static RequestPostProcessor gateStaff(String id) {
        return account(id, "gate-staff");
    }

    private static RequestPostProcessor account(String id, String role) {
        return jwt().jwt(token -> token.subject(id).claim("realm_access", Map.of("roles", List.of(role))))
                .authorities(Role::authoritiesOf);
    }
}
