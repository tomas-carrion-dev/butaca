package com.butaca.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaAdmin;

/** What happens while Kafka does not answer. With a real one, it is in {@link SendingTest}. */
@ExtendWith(OutputCaptureExtension.class)
class MessagingStartTest {

    private static final Duration LIMIT = Duration.ofSeconds(10);

    @Test
    void aLongWaitForKafkaIsAnError(CapturedOutput output) {
        var start = start(() -> {
            throw new KafkaException("Fails on purpose");
        });

        await().atMost(LIMIT).untilAsserted(() -> assertThat(output.getAll()).contains("not ready after 2 attempts"));
        start.stop();

        assertThat(output.getAll().lines().filter(line -> line.contains("not ready after 1 ")))
                .singleElement()
                .asString()
                .contains(" WARN ");
        assertThat(output.getAll().lines().filter(line -> line.contains("not ready after 2 ")))
                .singleElement()
                .asString()
                .contains(" ERROR ");
    }

    @Test
    void stoppingDoesNotWaitForKafka(CapturedOutput output) throws InterruptedException {
        var waiting = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        var start = start(() -> {
            waiting.countDown();
            try {
                new CountDownLatch(1).await();
            } catch (InterruptedException _) {
                interrupted.countDown();
                throw new KafkaException("Interrupted");
            }
        });
        assertThat(waiting.await(LIMIT.toSeconds(), TimeUnit.SECONDS)).isTrue();

        start.stop();

        assertThat(interrupted.await(LIMIT.toSeconds(), TimeUnit.SECONDS)).isTrue();
        assertThat(output.getAll()).doesNotContain("not ready");
    }

    private static MessagingStart start(Runnable createTopics) {
        var admin = new KafkaAdmin(Map.of()) {
            @Override
            public void createOrModifyTopics(NewTopic... topics) {
                createTopics.run();
            }
        };
        var start = new MessagingStart(admin, List.of(), List.of(), 2);
        start.start();
        return start;
    }
}
