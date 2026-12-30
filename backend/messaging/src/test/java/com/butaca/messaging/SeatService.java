package com.butaca.messaging;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** A service that sends messages to a topic and receives them. Each name has its own topic and group. */
@SpringBootConfiguration(proxyBeanMethods = false)
@EnableAutoConfiguration
class SeatService {

    static Running start(String name, String... properties) {
        var all = Stream.concat(
                Stream.of(
                        "seats.name=" + name,
                        "spring.kafka.bootstrap-servers=" + Servers.KAFKA.getBootstrapServers(),
                        "spring.datasource.url=" + Servers.POSTGRES.getJdbcUrl(),
                        "spring.datasource.username=" + Servers.POSTGRES.getUsername(),
                        "spring.datasource.password=" + Servers.POSTGRES.getPassword()),
                Stream.of(properties));
        return start(all);
    }

    /** A process with its properties already complete, as the ones of a command line. */
    private static Running start(Stream<String> properties) {
        return new Running(new SpringApplicationBuilder(SeatService.class)
                .web(WebApplicationType.NONE)
                .run(properties.map(property -> "--" + property).toArray(String[]::new)));
    }

    /** Saves a message and dies at once, without closing anything. */
    public static void main(String[] properties) {
        start(Stream.of(properties)).publish(SeatTaken.any());
        Runtime.getRuntime().halt(9);
    }

    // All in one class on purpose: Spring asks for what leaves before it creates the rest
    @Bean
    OutgoingMessages outgoing(@Value("${seats.name}") String name) {
        return OutgoingMessages.to(name + ".events")
                .with("SeatTaken", SeatTaken.class, SeatTaken::headers, SeatTaken::seat);
    }

    @Bean
    IncomingMessages incoming(@Value("${seats.name}") String name, Handler handler) {
        return IncomingMessages.of(name, name + ".events", name + ".late")
                .with("SeatTaken", SeatTaken.class, handler::on);
    }

    @Bean
    Handler handler(JdbcClient jdbc, TransactionTemplate transaction) {
        jdbc.sql("CREATE TABLE IF NOT EXISTS seat (id UUID NOT NULL)").update();
        return new Handler(jdbc, transaction);
    }

    /** Uses the database in each message, as every real handler. */
    static final class Handler {

        final List<SeatTaken> received = new CopyOnWriteArrayList<>();
        final List<String> correlationIds = new CopyOnWriteArrayList<>();
        volatile Consumer<SeatTaken> behaviour = _ -> {};

        private final JdbcClient jdbc;
        private final TransactionTemplate transaction;

        Handler(JdbcClient jdbc, TransactionTemplate transaction) {
            this.jdbc = jdbc;
            this.transaction = transaction;
        }

        void on(SeatTaken message) {
            transaction.executeWithoutResult(_ -> {
                jdbc.sql("INSERT INTO seat VALUES (?)").param(message.seat()).update();
                behaviour.accept(message);
            });
            received.add(message);
            correlationIds.add(MDC.get("correlationId"));
        }

        List<UUID> receivedIds() {
            return received.stream().map(SeatTaken::id).toList();
        }
    }

    record Running(ConfigurableApplicationContext context) implements AutoCloseable {

        Handler handler() {
            return context.getBean(Handler.class);
        }

        JdbcClient jdbc() {
            return context.getBean(JdbcClient.class);
        }

        /** Saves a seat and its message in one transaction. */
        SeatTaken publish(SeatTaken message) {
            context.getBean(TransactionTemplate.class).executeWithoutResult(_ -> {
                jdbc().sql("INSERT INTO seat VALUES (?)").param(message.seat()).update();
                context.publishEvent(message);
            });
            return message;
        }

        boolean isSaved(SeatTaken message) {
            return jdbc().sql("SELECT count(*) FROM seat WHERE id = ?")
                            .param(message.seat())
                            .query(Integer.class)
                            .single()
                    > 0;
        }

        /** The messages in the registry: the ones that Kafka has not confirmed. */
        List<String> unconfirmed() {
            return jdbc().sql("SELECT status FROM events.event_publication")
                    .query(String.class)
                    .list();
        }

        @Override
        public void close() {
            context.close();
        }
    }
}
