package com.butaca.web;

import java.util.List;
import java.util.function.Supplier;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/** Joins the {@link Permissions} of every module of the service, and rejects what none of them declares. */
final class DeclaredPermissions implements AuthorizationManager<RequestAuthorizationContext> {

    private final List<Permissions.Rule> rules;

    DeclaredPermissions(List<Permissions> modules) {
        this.rules = modules.stream().flatMap(Permissions::rules).toList();
    }

    @Override
    public AuthorizationDecision authorize(
            Supplier<? extends Authentication> account, RequestAuthorizationContext request) {
        var matching = rules.stream().filter(rule -> rule.matches(request)).toList();
        return new AuthorizationDecision(
                !matching.isEmpty() && matching.stream().allMatch(rule -> rule.allows(account, request)));
    }
}
