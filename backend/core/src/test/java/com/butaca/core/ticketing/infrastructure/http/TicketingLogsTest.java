package com.butaca.core.ticketing.infrastructure.http;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.Accounts.gateStaff;
import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static com.butaca.core.ticketing.OrderBuilder.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.butaca.core.ticketing.OrderBuilder;
import com.butaca.core.ticketing.PublishedResults;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.core.ticketing.TicketingTest;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/** With the logs of Spring at DEBUG, which write each request, answer and message. */
@TicketingTest
@ExtendWith(OutputCaptureExtension.class)
class TicketingLogsTest {

    private static final String[] VERBOSE = {"com.butaca", "org.springframework"};

    @Autowired
    private MockMvc api;

    @Autowired
    private TicketingScenario scenario;

    @Autowired
    private PublishedResults results;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private LoggingSystem logging;

    @BeforeEach
    void logMore() {
        for (String logger : VERBOSE) {
            logging.setLogLevel(logger, LogLevel.DEBUG);
        }
    }

    @AfterEach
    void logAsBefore() {
        for (String logger : VERBOSE) {
            logging.setLogLevel(logger, null);
        }
    }

    @Test
    void neverHaveTheCodeTheKeyOrTheName(
            CapturedOutput output, @Value("${butaca.ticketing.signing-key}") String signingKey) throws Exception {
        var order = anOrder().withoutSeats(1).build();
        transaction.executeWithoutResult(_ -> events.publishEvent(message(order)));
        await().atMost(Duration.ofSeconds(10))
                .until(() -> !results.issued(order.id()).isEmpty());
        String code = scenario.codeOf(order);
        String altered = code.substring(0, code.length() - 2) + "..";
        var show = order.show().id().value();

        var ticket = scenario.ticketsOf(order.id()).getFirst().value();
        assertThat(send(get("/api/v1/tickets").with(buyer(order.buyer().value().toString()))))
                .isEqualTo(200);
        assertThat(send(get("/api/v1/tickets/" + ticket + "/credential")
                        .with(buyer(order.buyer().value().toString()))))
                .isEqualTo(200);
        assertThat(send(checkIn(show, code))).isEqualTo(201);
        assertThat(send(checkIn(show, code))).isEqualTo(409);
        assertThat(send(checkIn(UUID.randomUUID(), code))).isEqualTo(422);
        assertThat(send(checkIn(show, altered))).isEqualTo(422);

        assertThat(output.getAll())
                .contains("CheckInRequest[", "CheckInDetails[", "CredentialDetails[")
                .doesNotContain(code, altered, signingKey, OrderBuilder.ATTENDEE);
    }

    private static MockHttpServletRequestBuilder checkIn(UUID show, String code) {
        return post("/api/v1/check-ins")
                .with(gateStaff(UUID.randomUUID().toString()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"showId": "%s", "deviceId": "%s", "credential": "%s"}""".formatted(show, UUID.randomUUID(), code));
    }

    private int send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse().getStatus();
    }
}
