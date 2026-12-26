package com.butaca.core;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** A PostgreSQL of its own for each Spring context, so no context sees the events of another. */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return newPostgres();
    }

    /** For a test that starts its own applications. */
    public static PostgreSQLContainer newPostgres() {
        // The version of infra/compose.yaml
        return new PostgreSQLContainer("postgres:18.7");
    }
}
