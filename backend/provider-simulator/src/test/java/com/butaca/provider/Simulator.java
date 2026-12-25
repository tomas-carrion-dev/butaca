package com.butaca.provider;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The simulator started as it runs outside the tests, on a free port and with a PostgreSQL of its own. */
final class Simulator {

    private Simulator() {}

    /** One for every test that does not restart it. Testcontainers removes its database at the end. */
    static ConfigurableApplicationContext shared() {
        return Shared.APPLICATION;
    }

    static ProviderClient client(ConfigurableApplicationContext application) {
        int port = ((WebServerApplicationContext) application).getWebServer().getPort();
        return new ProviderClient("http://localhost:" + port);
    }

    static PostgreSQLContainer startDatabase() {
        // The version of infra/compose.yaml
        var database = new PostgreSQLContainer("postgres:18.7");
        database.start();
        return database;
    }

    static ConfigurableApplicationContext start(PostgreSQLContainer database, String... more) {
        List<String> arguments = new ArrayList<>(List.of(
                "--server.port=0",
                "--spring.datasource.url=" + database.getJdbcUrl(),
                "--spring.datasource.username=" + database.getUsername(),
                "--spring.datasource.password=" + database.getPassword()));
        arguments.addAll(List.of(more));
        return ProviderSimulatorApplication.start(arguments.toArray(String[]::new));
    }

    private static final class Shared {
        static final ConfigurableApplicationContext APPLICATION = start(startDatabase());
    }
}
