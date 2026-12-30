package com.butaca.web;

import static com.butaca.web.Permissions.anyone;
import static com.butaca.web.Permissions.only;
import static com.butaca.web.Role.BUYER;
import static com.butaca.web.Role.ORGANIZER;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.butaca.shared.BuyerId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** A library with two modules. It only adds the dependency, as a real service does. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import(InventedService.Endpoints.class)
class InventedService {

    static final String ACCOUNT = "5b0f6f0e-6d0b-4c53-9d53-0f6a5c1f7a01";

    @Bean
    Permissions books() {
        return Permissions.of(
                anyone(GET, "/books", "/books/{bookId}", "/failure", "/cookie"), only(ORGANIZER, POST, "/books"));
    }

    @Bean
    Permissions loans() {
        return Permissions.of(only(BUYER, GET, "/loans"), only(ORGANIZER, GET, "/books/drafts"));
    }

    static RequestPostProcessor account(String role) {
        return jwt().jwt(token -> token.subject(ACCOUNT).claim("realm_access", Map.of("roles", List.of(role))))
                .authorities(Role::authoritiesOf);
    }

    @RestController
    static class Endpoints {

        /** Answers with what the logs of the request have. */
        @GetMapping("/books")
        String list(@RequestParam(defaultValue = "1") @Max(100) int limit) {
            return MDC.get("correlationId");
        }

        @PostMapping("/books")
        void create(@RequestHeader("Idempotency-Key") String key, @Valid @RequestBody Book book) {}

        /** The one of the other module. The rule of {@code /books/{bookId}} matches it too. */
        @GetMapping("/books/drafts")
        String drafts() {
            return "drafts";
        }

        @GetMapping("/loans")
        String loans(BuyerId buyer) {
            return buyer.value().toString();
        }

        @GetMapping("/forgotten")
        String forgotten() {
            return "forgotten";
        }

        @GetMapping("/cookie")
        void cookie(@CookieValue("session") String session) {}

        @GetMapping("/failure")
        void fail() {
            throw new IllegalStateException("internal detail");
        }
    }

    record Book(
            @NotBlank @Size(max = 5) String title, @NotBlank String author) {}
}
