package com.butaca.messaging;

import static com.butaca.messaging.Servers.KAFKA;
import static com.butaca.messaging.Servers.LIMIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.messaging.SeatService.Running;
import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class SendingTest {

    @Test
    void aMessageLeavesWithItsKeyAndOnlyItsHeaders() {
        try (var service = SeatService.start("format")) {
            var message = service.publish(SeatTaken.any());

            var sent = new Topic("format.events").waitFor(1).getFirst();

            assertThat(sent.key()).isEqualTo(message.seat().toString());
            assertThat(Topic.headersOf(sent)).isEqualTo(Topic.headersOf(message, "SeatTaken"));
            assertThat(sent.value()).contains(message.id().toString()).doesNotContain("note", "com.butaca");
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.unconfirmed()).isEmpty());
        }
    }

    @Test
    void aMessageIsNotCompleteUntilKafkaConfirmsIt() {
        try (var service = SeatService.start("frozen")) {
            // With a first message, the client already knows the topic. Without it, the next one would not leave
            service.publish(SeatTaken.any());
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.unconfirmed()).isEmpty());
            Servers.pause(KAFKA);
            SeatTaken message;
            try {
                message = service.publish(SeatTaken.any());
                await().during(Duration.ofMillis(800))
                        .atMost(LIMIT)
                        .untilAsserted(() -> assertThat(service.unconfirmed()).hasSize(1));
            } finally {
                Servers.unpause(KAFKA);
            }

            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.unconfirmed()).isEmpty());
            assertThat(new Topic("frozen.events").read())
                    .extracting(Topic::idOf)
                    .contains(message.id());
        }
    }

    @Test
    void withKafkaStoppedTheChangeIsSavedAndTheMessagesLeaveWhenItIsBack(CapturedOutput output) {
        try (var service = SeatService.start("stopped")) {
            new Topic("stopped.events").waitFor(0);
            List<SeatTaken> messages;
            Servers.stop(KAFKA);
            try {
                // More than the connections to the database
                messages = Stream.generate(() -> service.publish(SeatTaken.any()))
                        .limit(20)
                        .toList();
                assertThat(messages).allMatch(service::isSaved);
                await().atMost(LIMIT)
                        .untilAsserted(() -> assertThat(output.getAll())
                                .contains("Kafka did not confirm message "
                                        + messages.getLast().id()));
                assertThat(service.unconfirmed()).hasSize(20);
            } finally {
                Servers.startAgain(KAFKA);
            }

            await().atMost(LIMIT.multipliedBy(2))
                    .untilAsserted(() -> assertThat(service.handler().receivedIds())
                            .containsAll(messages.stream().map(SeatTaken::id).toList()));
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.unconfirmed()).isEmpty());
            assertThat(output.getAll()).doesNotContain(SeatTaken.SECRET, "Rebootstrapping");
            assertThat(linesAbout("did not confirm", output)).isNotEmpty().allMatch(line -> line.contains(" WARN "));
            assertThat(output.getAll().lines().filter(line -> line.startsWith("\tat ")))
                    .isEmpty();
        }
    }

    @Test
    void aServiceStartsWithKafkaStoppedAndCreatesItsTopicsLater() {
        Servers.stop(KAFKA);
        Running service;
        try {
            service = SeatService.start("early");
        } finally {
            Servers.startAgain(KAFKA);
        }
        try (service) {
            var message = service.publish(SeatTaken.any());

            await().atMost(LIMIT.multipliedBy(2))
                    .untilAsserted(
                            () -> assertThat(service.handler().receivedIds()).contains(message.id()));
        }
    }

    @Test
    void aMessageSavedByAProcessThatDiedLeavesWhenItStartsAgain() throws IOException, InterruptedException {
        Servers.waitForKafka();
        // With Kafka frozen, the message cannot leave before the process dies
        Servers.pause(KAFKA);
        try {
            assertThat(runUntilItDies("killed")).isEqualTo(9);
        } finally {
            Servers.unpause(KAFKA);
        }

        try (var service = SeatService.start("killed")) {
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.handler().received).isNotEmpty());
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.unconfirmed()).isEmpty());
        }
    }

    private static int runUntilItDies(String name) throws IOException, InterruptedException {
        var java = ProcessHandle.current().info().command().orElseThrow();
        var process = new ProcessBuilder(
                        java,
                        "-Duser.timezone=UTC",
                        "-cp",
                        System.getProperty("java.class.path"),
                        SeatService.class.getName(),
                        "seats.name=" + name,
                        "spring.kafka.bootstrap-servers=" + KAFKA.getBootstrapServers(),
                        "spring.datasource.url=" + Servers.POSTGRES.getJdbcUrl(),
                        "spring.datasource.username=" + Servers.POSTGRES.getUsername(),
                        "spring.datasource.password=" + Servers.POSTGRES.getPassword())
                .redirectErrorStream(true)
                .redirectOutput(new File("target/killed-process.log"))
                .start();
        assertThat(process.waitFor(60, TimeUnit.SECONDS)).isTrue();
        return process.exitValue();
    }

    private static List<String> linesAbout(String text, CapturedOutput output) {
        return output.getAll().lines().filter(line -> line.contains(text)).toList();
    }
}
