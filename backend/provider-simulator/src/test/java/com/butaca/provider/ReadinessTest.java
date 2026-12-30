package com.butaca.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

/** What the check of the container reads, in a service without Spring Security. */
class ReadinessTest {

    @Test
    void itDependsOnTheServiceAndItsDatabaseAndShowsNoDetails() throws Exception {
        try (var database = Simulator.startDatabase();
                var application = Simulator.start(database)) {
            var ready = get(application, "/actuator/health/readiness");
            assertThat(ready.statusCode()).isEqualTo(200);
            assertThat(ready.body()).isEqualTo("{\"status\":\"UP\"}");
            assertThat(get(application, "/actuator/env").statusCode()).isEqualTo(404);

            AvailabilityChangeEvent.publish(application, ReadinessState.REFUSING_TRAFFIC);
            assertThat(get(application, "/actuator/health/readiness").statusCode())
                    .isEqualTo(503);
            AvailabilityChangeEvent.publish(application, ReadinessState.ACCEPTING_TRAFFIC);
            assertThat(get(application, "/actuator/health/readiness").statusCode())
                    .isEqualTo(200);

            database.stop();

            var notReady = get(application, "/actuator/health/readiness");
            assertThat(notReady.statusCode()).isEqualTo(503);
            assertThat(notReady.body()).isEqualTo("{\"status\":\"DOWN\"}");
        }
    }

    private static HttpResponse<String> get(ConfigurableApplicationContext application, String path) throws Exception {
        int port = ((WebServerApplicationContext) application).getWebServer().getPort();
        try (var client = HttpClient.newHttpClient()) {
            var address = URI.create("http://localhost:" + port + path);
            return client.send(HttpRequest.newBuilder(address).build(), BodyHandlers.ofString());
        }
    }
}
