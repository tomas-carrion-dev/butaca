package com.butaca.core.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.ApplicationModuleTest;

@ApplicationModuleTest
@Import(PostgresTestConfiguration.class)
class BookingModuleTest {

    @Autowired
    private JdbcClient jdbc;

    @Test
    void runsOnlyTheRootMigrationAndItsOwn() {
        assertThat(jdbc.sql("SELECT tablename FROM pg_tables WHERE tablename LIKE 'flyway%'")
                        .query(String.class)
                        .list())
                .containsExactlyInAnyOrder("flyway_schema_history", "flyway_schema_history_booking");
        assertThat(jdbc.sql("SELECT nspname FROM pg_namespace WHERE nspname NOT LIKE 'pg\\_%'")
                        .query(String.class)
                        .list())
                .containsExactlyInAnyOrder("information_schema", "public", "events", "booking");
    }
}
