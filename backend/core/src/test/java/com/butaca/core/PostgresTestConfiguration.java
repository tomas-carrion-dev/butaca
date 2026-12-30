package com.butaca.core;

import com.butaca.core.programs.MessagesOnTheirWay;
import com.butaca.core.programs.ModuleDatabases;
import java.util.List;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** A PostgreSQL of its own for each Spring context, so no context sees the events of another. */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return newPostgres();
    }

    /** Every module is in the only database of the application. */
    @Bean
    ModuleDatabases moduleDatabases(JdbcClient jdbc) {
        return ModuleDatabases.together(jdbc);
    }

    @Bean
    MessagesOnTheirWay messagesOnTheirWay(ModuleDatabases databases) {
        return new MessagesOnTheirWay(databases, List.of());
    }

    /** For a test that starts its own applications. */
    public static PostgreSQLContainer newPostgres() {
        // The version of infra/compose.yaml
        return new PostgreSQLContainer("postgres:18.7");
    }
}
