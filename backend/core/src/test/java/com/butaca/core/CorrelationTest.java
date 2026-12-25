package com.butaca.core;

import static com.butaca.core.catalog.CatalogScenario.ORGANIZER;
import static com.butaca.core.catalog.ShowJson.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.core.catalog.CatalogScenario;
import com.butaca.core.catalog.CatalogTest;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.modulith.events.ApplicationModuleListener;

/** One id for a request, its messages and the logs of whoever receives them. */
@CatalogTest
@Import(CorrelationTest.Listener.class)
class CorrelationTest {

    private static final String HEADER = "X-Correlation-Id";

    @Autowired
    private CatalogScenario scenario;

    @Autowired
    private Listener listener;

    @Test
    void eachAnswerHasItsOwnId() throws Exception {
        var first = idOf(scenario.send(get("/api/v1/shows")));
        var second = idOf(scenario.send(get("/api/v1/shows")));

        assertThat(first).isNotEqualTo(second);
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void aRejectedRequestHasAnId() throws Exception {
        var response = scenario.send(get("/api/v1/orders"));

        assertThat(response.getStatus()).isEqualTo(401);
        idOf(response);
    }

    @Test
    void theIdOfTheClientIsIgnored() throws Exception {
        var chosen = UUID.randomUUID();

        var response = scenario.send(get("/api/v1/shows").header(HEADER, chosen));

        assertThat(idOf(response)).isNotEqualTo(chosen);
    }

    @Test
    void theMessageAndTheLogsOfItsListenerHaveTheIdOfTheRequest() throws Exception {
        var show = scenario.draft(aShow());

        var id = idOf(scenario.publish(show, ORGANIZER));

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(listener.received()).containsKey(show));
        assertThat(listener.received().get(show)).isEqualTo(new Received(id, id.toString()));
    }

    private static UUID idOf(MockHttpServletResponse response) {
        assertThat(response.getHeaders(HEADER)).hasSize(1);
        return UUID.fromString(response.getHeader(HEADER));
    }

    record Received(UUID inMessage, String inLogs) {}

    static class Listener {

        private final Map<UUID, Received> received = new ConcurrentHashMap<>();

        // A method, not field access: callers hold a proxy, whose own fields are empty
        Map<UUID, Received> received() {
            return received;
        }

        @ApplicationModuleListener
        void on(ShowPublished message) {
            received.put(
                    message.showId().value(),
                    new Received(message.headers().correlationId(), String.valueOf(MDC.get("correlationId"))));
        }
    }
}
