package com.butaca.core.programs;

import com.butaca.core.KafkaTestConfiguration;
import com.butaca.messaging.IncomingMessages;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The database of one program and its Kafka, with connections for the test that do not depend on whether the program runs. */
public final class Database implements AutoCloseable {

    private final HikariDataSource connections = new HikariDataSource();
    private final JdbcClient client = JdbcClient.create(connections);

    /** Empty for a program without messages. */
    private final Optional<KafkaContainer> kafka;

    private Database(PostgreSQLContainer postgres, String url, Optional<KafkaContainer> kafka) {
        this.kafka = kafka;
        connections.setJdbcUrl(url);
        connections.setUsername(postgres.getUsername());
        connections.setPassword(postgres.getPassword());
        connections.setMinimumIdle(0);
    }

    /** The one that the container already has. */
    static Database of(PostgreSQLContainer postgres, KafkaContainer kafka) {
        return new Database(postgres, postgres.getJdbcUrl(), Optional.of(kafka));
    }

    /** A new one in the same container, for a program without messages. */
    public static Database create(PostgreSQLContainer postgres, String name) throws SQLException {
        return create(postgres, name, Optional.empty());
    }

    /** @param kafka of nobody else: another database would receive a part of the messages of this one */
    static Database create(PostgreSQLContainer postgres, String name, KafkaContainer kafka) throws SQLException {
        return create(postgres, name, Optional.of(kafka));
    }

    private static Database create(PostgreSQLContainer postgres, String name, Optional<KafkaContainer> kafka)
            throws SQLException {
        try (var connection = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + name);
        }
        return new Database(
                postgres, postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + name), kafka);
    }

    public JdbcClient client() {
        return client;
    }

    /** For the command line of its program. */
    public List<String> arguments() {
        var arguments = new ArrayList<>(List.of(
                "--spring.datasource.url=" + connections.getJdbcUrl(),
                "--spring.datasource.username=" + connections.getUsername(),
                "--spring.datasource.password=" + connections.getPassword()));
        kafka.ifPresent(server -> arguments.addAll(List.of(
                "--" + KafkaTestConfiguration.WITH_MESSAGING,
                "--spring.kafka.bootstrap-servers=" + server.getBootstrapServers())));
        return arguments;
    }

    /** The groups that a program with this database declares. */
    List<KafkaGroup> groupsOf(ApplicationContext application) {
        return kafka.stream()
                .flatMap(server -> application.getBeanProvider(IncomingMessages.class).stream()
                        .map(messages -> new KafkaGroup(server, messages)))
                .toList();
    }

    @Override
    public void close() {
        connections.close();
    }
}
