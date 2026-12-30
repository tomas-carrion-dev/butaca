package com.butaca.core.programs;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The database of one program, with connections for the test that do not depend on whether the program runs. */
public final class Database implements AutoCloseable {

    private final HikariDataSource connections = new HikariDataSource();
    private final JdbcClient client = JdbcClient.create(connections);

    private Database(PostgreSQLContainer postgres, String url) {
        connections.setJdbcUrl(url);
        connections.setUsername(postgres.getUsername());
        connections.setPassword(postgres.getPassword());
        connections.setMinimumIdle(0);
    }

    /** The one that the container already has. */
    public static Database of(PostgreSQLContainer postgres) {
        return new Database(postgres, postgres.getJdbcUrl());
    }

    /** A new one in the same container. */
    public static Database create(PostgreSQLContainer postgres, String name) throws SQLException {
        try (var connection = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + name);
        }
        return new Database(postgres, postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + name));
    }

    public JdbcClient client() {
        return client;
    }

    /** For the command line of its program. */
    public List<String> arguments() {
        return List.of(
                "--spring.datasource.url=" + connections.getJdbcUrl(),
                "--spring.datasource.username=" + connections.getUsername(),
                "--spring.datasource.password=" + connections.getPassword());
    }

    @Override
    public void close() {
        connections.close();
    }
}
