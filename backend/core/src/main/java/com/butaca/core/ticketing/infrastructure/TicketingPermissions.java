package com.butaca.core.ticketing.infrastructure;

import static com.butaca.web.Permissions.only;
import static com.butaca.web.Role.BUYER;
import static com.butaca.web.Role.GATE_STAFF;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import com.butaca.web.Permissions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Who can call each endpoint of Ticketing. The table is the one of docs/architecture/contracts.md. */
@Configuration(proxyBeanMethods = false)
class TicketingPermissions {

    @Bean
    Permissions ticketingEndpoints() {
        return Permissions.of(
                only(BUYER, GET, "/api/v1/tickets", "/api/v1/tickets/{ticketId}/credential"),
                only(GATE_STAFF, POST, "/api/v1/check-ins"));
    }
}
