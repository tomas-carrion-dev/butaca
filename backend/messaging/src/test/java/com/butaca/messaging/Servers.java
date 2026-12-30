package com.butaca.messaging;

import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.admin.Admin;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One Kafka and one PostgreSQL for all the tests. Their ports are fixed, so they can stop and come back. */
final class Servers {

    static final Duration LIMIT = Duration.ofSeconds(30);

    // The versions of infra/compose.yaml
    static final KafkaContainer KAFKA = withFixedPort(new KafkaContainer("apache/kafka:4.4.0"), 9092)
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");

    static final PostgreSQLContainer POSTGRES = withFixedPort(new PostgreSQLContainer("postgres:18.7"), 5432);

    static {
        Startables.deepStart(KAFKA, POSTGRES).join();
    }

    private Servers() {}

    static void stop(GenericContainer<?> server) {
        server.getDockerClient()
                .stopContainerCmd(server.getContainerId())
                .withTimeout(5)
                .exec();
    }

    static void startAgain(GenericContainer<?> server) {
        server.getDockerClient().startContainerCmd(server.getContainerId()).exec();
    }

    static void pause(GenericContainer<?> server) {
        server.getDockerClient().pauseContainerCmd(server.getContainerId()).exec();
    }

    static void unpause(GenericContainer<?> server) {
        server.getDockerClient().unpauseContainerCmd(server.getContainerId()).exec();
    }

    static Admin admin() {
        return Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()));
    }

    static void waitForKafka() {
        try (var admin = admin()) {
            await().atMost(LIMIT)
                    .ignoreExceptions()
                    .until(() -> admin.listTopics().names().get() != null);
        }
    }

    private static <T extends GenericContainer<?>> T withFixedPort(T server, int port) {
        try (var free = new ServerSocket(0)) {
            server.setPortBindings(List.of(free.getLocalPort() + ":" + port));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return server;
    }
}
