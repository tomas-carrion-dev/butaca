package com.butaca.core.catalog.infrastructure;

import static com.butaca.web.Permissions.anyone;
import static com.butaca.web.Permissions.only;
import static com.butaca.web.Role.ORGANIZER;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.butaca.web.Permissions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Who can call each endpoint of Catalog. The table is the one of docs/architecture/contracts.md. */
@Configuration(proxyBeanMethods = false)
class CatalogPermissions {

    @Bean
    Permissions catalogEndpoints() {
        return Permissions.of(
                anyone(GET, "/api/v1/shows", "/api/v1/shows/{showId}"),
                only(ORGANIZER, POST, "/api/v1/shows", "/api/v1/shows/{showId}/publication"),
                only(ORGANIZER, PUT, "/api/v1/shows/{showId}/sales-policy"));
    }
}
