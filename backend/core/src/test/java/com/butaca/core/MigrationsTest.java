package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class MigrationsTest {

    private static final String FOREIGN_KEYS_ACROSS_SCHEMAS = """
            SELECT c.conname
            FROM pg_constraint c
            JOIN pg_class source ON source.oid = c.conrelid
            JOIN pg_class target ON target.oid = c.confrelid
            WHERE c.contype = 'f' AND source.relnamespace <> target.relnamespace
            """;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void everyModuleHasItsSchemaAndItsHistory() {
        var modules = ApplicationModules.of(ButacaApplication.class).stream()
                .map(module -> module.getIdentifier().toString())
                .toList();

        assertThat(modules).isNotEmpty().allSatisfy(module -> {
            assertThat(schemas()).contains(module);
            assertThat(tables()).contains("flyway_schema_history_" + module);
        });
    }

    @Test
    void noForeignKeyCrossesSchemas() {
        assertThat(foreignKeysAcrossSchemas()).isEmpty();
    }

    @Test
    void aForeignKeyAcrossSchemasIsFound() {
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly();
            jdbc.sql("CREATE TABLE catalog.target (id INT PRIMARY KEY)").update();
            jdbc.sql("CREATE TABLE booking.source (id INT CONSTRAINT crossing REFERENCES catalog.target)")
                    .update();

            assertThat(foreignKeysAcrossSchemas()).containsExactly("crossing");
        });
    }

    @Test
    void connectionsOfTheApplicationHaveTimeouts() {
        assertThat(setting("statement_timeout")).isEqualTo("5s");
        assertThat(setting("lock_timeout")).isEqualTo("2s");
    }

    private List<String> schemas() {
        return jdbc.sql("SELECT nspname FROM pg_namespace").query(String.class).list();
    }

    private List<String> tables() {
        return jdbc.sql("SELECT tablename FROM pg_tables").query(String.class).list();
    }

    private List<String> foreignKeysAcrossSchemas() {
        return jdbc.sql(FOREIGN_KEYS_ACROSS_SCHEMAS).query(String.class).list();
    }

    private String setting(String name) {
        return jdbc.sql("SELECT current_setting(?)")
                .param(name)
                .query(String.class)
                .single();
    }
}
