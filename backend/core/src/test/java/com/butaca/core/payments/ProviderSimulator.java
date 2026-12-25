package com.butaca.core.payments;

import com.butaca.provider.ProviderSimulatorApplication;
import com.butaca.shared.OrderId;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The real simulator, with a database of its own in the container of the test. */
public final class ProviderSimulator implements AutoCloseable {

    private static final String DATABASE = "butaca_provider";

    private final PostgreSQLContainer postgres;
    private final int port;
    private ConfigurableApplicationContext application;

    ProviderSimulator(PostgreSQLContainer postgres) throws SQLException {
        this.postgres = postgres;
        try (var connection = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + DATABASE);
        }
        this.application = start(0);
        this.port = ((WebServerApplicationContext) application).getWebServer().getPort();
    }

    private ConfigurableApplicationContext start(int onPort) {
        return ProviderSimulatorApplication.start(
                "--server.port=" + onPort,
                "--spring.datasource.url="
                        + postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + DATABASE),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword(),
                // JPA comes with the classpath of core. By default, each request that never gets an answer
                // would keep a connection, and eight of them leave the simulator without any
                "--spring.jpa.open-in-view=false",
                "--provider-simulator.slow-answer=300ms",
                "--provider-simulator.late-processing=2s");
    }

    public String url() {
        return "http://localhost:" + port;
    }

    /** From now on it refuses every connection. */
    public void stop() {
        application.close();
    }

    /** In the same address and with the same data. */
    public void startAgain() {
        application = start(port);
    }

    /** The movements of the order, oldest first. */
    public List<String> ledger(OrderId order) {
        var page = RestClient.create(url())
                .get()
                .uri("/v1/ledger?reference={order}", order.value())
                .retrieve()
                .body(Page.class);
        return page.items().stream().map(Entry::type).toList();
    }

    private record Page(List<Entry> items) {}

    private record Entry(String type) {}

    @Override
    public void close() {
        application.close();
    }
}
