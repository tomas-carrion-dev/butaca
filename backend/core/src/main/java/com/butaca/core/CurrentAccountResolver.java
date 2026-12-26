package com.butaca.core;

import com.butaca.shared.BuyerId;
import com.butaca.shared.OrganizerId;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gives a controller the account that makes the request, when it declares a {@link BuyerId} or an
 * {@link OrganizerId} parameter.
 *
 * <p>Without this class, Spring would fill those parameters from the query string, and anyone could
 * act as another person.
 */
class CurrentAccountResolver implements HandlerMethodArgumentResolver {

    private static final Map<Class<?>, Function<UUID, Object>> ACCOUNT_TYPES =
            Map.of(BuyerId.class, BuyerId::new, OrganizerId.class, OrganizerId::new);

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return ACCOUNT_TYPES.containsKey(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            @Nullable ModelAndViewContainer container,
            NativeWebRequest request,
            @Nullable WebDataBinderFactory binderFactory) {
        Principal principal = request.getUserPrincipal();
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        UUID accountId = UUID.fromString(principal.getName());
        return ACCOUNT_TYPES.get(parameter.getParameterType()).apply(accountId);
    }
}
