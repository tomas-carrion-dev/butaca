package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What the check of the container reads. Here nobody answers at the address of Kafka. */
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {KafkaTestConfiguration.WITH_MESSAGING, "spring.kafka.bootstrap-servers=localhost:1"})
@Import(PostgresTestConfiguration.class)
// It stops its database
@DirtiesContext
class ReadinessTest {

    @LocalServerPort
    private int port;

    @Test
    void itDependsOnTheServiceAndItsDatabaseAndNotOnKafka(
            @Autowired PostgreSQLContainer postgres, @Autowired ApplicationContext application) throws Exception {
        var ready = readiness();
        assertThat(ready.statusCode()).isEqualTo(200);
        assertThat(ready.body()).isEqualTo("{\"status\":\"UP\"}");

        AvailabilityChangeEvent.publish(application, ReadinessState.REFUSING_TRAFFIC);
        assertThat(readiness().statusCode()).isEqualTo(503);
        AvailabilityChangeEvent.publish(application, ReadinessState.ACCEPTING_TRAFFIC);
        assertThat(readiness().statusCode()).isEqualTo(200);

        postgres.stop();

        var notReady = readiness();
        assertThat(notReady.statusCode()).isEqualTo(503);
        assertThat(notReady.body()).isEqualTo("{\"status\":\"DOWN\"}");
    }

    private HttpResponse<String> readiness() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var address = URI.create("http://localhost:" + port + "/actuator/health/readiness");
            return client.send(HttpRequest.newBuilder(address).build(), BodyHandlers.ofString());
        }
    }
}
