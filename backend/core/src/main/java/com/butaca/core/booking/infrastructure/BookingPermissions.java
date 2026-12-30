package com.butaca.core.booking.infrastructure;

import static com.butaca.web.Permissions.anyone;
import static com.butaca.web.Permissions.only;
import static com.butaca.web.Role.BUYER;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import com.butaca.web.Permissions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Who can call each endpoint of Booking. The table is the one of docs/architecture/contracts.md. */
@Configuration(proxyBeanMethods = false)
class BookingPermissions {

    @Bean
    Permissions bookingEndpoints() {
        return Permissions.of(
                anyone(GET, "/api/v1/shows/{showId}/availability"),
                only(
                        BUYER,
                        GET,
                        "/api/v1/shows/{showId}/allowance",
                        "/api/v1/holds/{holdId}",
                        "/api/v1/orders",
                        "/api/v1/orders/{orderId}"),
                only(BUYER, POST, "/api/v1/holds", "/api/v1/orders"),
                only(BUYER, DELETE, "/api/v1/holds/{holdId}"));
    }
}
