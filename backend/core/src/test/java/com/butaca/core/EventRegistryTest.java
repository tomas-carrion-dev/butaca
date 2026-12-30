package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.filter.annotation.TypeExcludeFilters;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.MetadataReaderFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "butaca.events.resubmission-interval=1h")
@TypeExcludeFilters(WithoutPayments.class)
@Import({PostgresTestConfiguration.class, EventRegistryTest.Listener.class})
class EventRegistryTest {

    private static final Duration LIMIT = Duration.ofSeconds(10);

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private Listener listener;

    @BeforeEach
    void reset() {
        jdbc.sql("DELETE FROM events.event_publication").update();
        listener.fail(false);
        listener.received().clear();
    }

    @Test
    void aRolledBackTransactionLeavesNoPublication() {
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly();
            events.publishEvent(message());
            assertThat(publications()).isOne();
        });

        assertThat(publications()).isZero();
        assertThat(listener.received()).isEmpty();
    }

    @Test
    void aHandledPublicationIsDeleted() {
        var message = message();

        publish(message);

        await().atMost(LIMIT).untilAsserted(() -> assertThat(publications()).isZero());
        assertThat(listener.received()).containsExactly(message);
    }

    @Test
    void aFailedPublicationIsDeliveredAgainAfterARestart(@Autowired PostgreSQLContainer postgres) {
        listener.fail(true);
        var message = message();
        publish(message);
        await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).containsExactly("FAILED"));

        try (var restarted = restart(postgres)) {
            var redelivered = restarted.getBean(Listener.class).received();
            await().atMost(LIMIT).untilAsserted(() -> assertThat(publications()).isZero());
            assertThat(redelivered).containsExactly(message);
        }
    }

    private static org.springframework.context.ConfigurableApplicationContext restart(PostgreSQLContainer postgres) {
        return new SpringApplicationBuilder(ButacaApplication.class, Listener.class)
                .web(WebApplicationType.NONE)
                .initializers(context -> {
                    context.getBeanFactory().registerSingleton("withoutTestClasses", new WithoutTestClasses());
                    context.getBeanFactory().registerSingleton("withoutPayments", new WithoutPayments());
                })
                .run(
                        "--spring.datasource.url=" + postgres.getJdbcUrl(),
                        "--spring.datasource.username=" + postgres.getUsername(),
                        "--spring.datasource.password=" + postgres.getPassword());
    }

    private void publish(AuthorizePayment message) {
        transaction.executeWithoutResult(status -> events.publishEvent(message));
    }

    private int publications() {
        return statuses().size();
    }

    private List<String> statuses() {
        return jdbc.sql("SELECT status FROM events.event_publication")
                .query(String.class)
                .list();
    }

    private static AuthorizePayment message() {
        var headers =
                new MessageHeaders(UUID.randomUUID(), Instant.parse("2026-12-24T18:30:00.123456Z"), UUID.randomUUID());
        return new AuthorizePayment(
                headers,
                new OrderId(UUID.randomUUID()),
                new ShowId(UUID.randomUUID()),
                new Money(4500, Currency.getInstance("EUR")),
                "tok_fictional");
    }

    static class Listener {

        private final List<AuthorizePayment> received = new CopyOnWriteArrayList<>();
        private volatile boolean failing;

        // Methods, not field access: callers hold a proxy, whose own fields are empty
        List<AuthorizePayment> received() {
            return received;
        }

        void fail(boolean fail) {
            failing = fail;
        }

        @ApplicationModuleListener
        void on(AuthorizePayment message) {
            if (failing) {
                throw new IllegalStateException("Fails on purpose");
            }
            received.add(message);
        }
    }

    /** Keeps the component scan of the second context away from the test classes, as in production. */
    private static class WithoutTestClasses extends TypeExcludeFilter {

        @Override
        public boolean match(MetadataReader reader, MetadataReaderFactory factory) {
            try {
                return reader.getResource().getURL().getPath().contains("/test-classes/");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof WithoutTestClasses;
        }

        @Override
        public int hashCode() {
            return WithoutTestClasses.class.hashCode();
        }
    }
}
