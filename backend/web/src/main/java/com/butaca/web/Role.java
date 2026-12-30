package com.butaca.web;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** The kinds of account, with the names that they have in Keycloak. */
public enum Role {
    BUYER("buyer"),
    ORGANIZER("organizer"),
    GATE_STAFF("gate-staff");

    private static final String PREFIX = "ROLE_";

    private final String authority;

    Role(String nameInKeycloak) {
        this.authority = PREFIX + nameInKeycloak;
    }

    String authority() {
        return authority;
    }

    /** Keycloak lists the roles of an account in {@code realm_access.roles}. */
    public static Collection<GrantedAuthority> authoritiesOf(Jwt token) {
        Map<String, Object> access = token.getClaimAsMap("realm_access");
        if (access == null || !(access.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream()
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority(PREFIX + role))
                .toList();
    }
}
