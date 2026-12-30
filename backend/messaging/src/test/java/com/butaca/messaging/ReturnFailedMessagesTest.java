package com.butaca.messaging;

import static com.butaca.messaging.Servers.KAFKA;
import static com.butaca.messaging.Servers.LIMIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.awaitility.Awaitility.await;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.MockConsumer;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.common.Node;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class ReturnFailedMessagesTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void aReturnedMessageIsHandledOnceWithItsKeyAndHeaders(CapturedOutput output) throws Exception {
        try (var service = SeatService.start("returned")) {
            var topic = new Topic("returned.events");
            var letters = new Topic("returned.dlq");
            topic.waitFor(0);
            service.handler().behaviour = _ -> {
                throw new IllegalStateException("Fails on purpose");
            };
            var message = SeatTaken.any();
            topic.send(message, JSON.writeValueAsString(message));
            letters.waitFor(1);
            service.handler().behaviour = _ -> {};

            ReturnFailedMessages.main(new String[] {KAFKA.getBootstrapServers(), "returned.dlq"});

            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.handler().received).containsExactly(message));
            var sent = topic.read();
            assertThat(sent).hasSize(2).allSatisfy(copy -> {
                assertThat(copy.key()).isEqualTo(message.seat().toString());
                assertThat(copy.value()).isEqualTo(JSON.writeValueAsString(message));
                assertThat(Topic.headersOf(copy)).isEqualTo(Topic.headersOf(message, "SeatTaken"));
            });
            assertThat(output.getOut())
                    .contains("1 messages returned to their topics")
                    .doesNotContain(SeatTaken.SECRET);

            assertThat(letters.read()).isEmpty();
            assertThat(ReturnFailedMessages.returnAll(KAFKA.getBootstrapServers(), "returned.dlq"))
                    .isZero();
            assertThat(service.handler().received).hasSize(1);
        }
    }

    @Test
    void aMessageWithoutItsTopicStaysWhereItIs() throws Exception {
        try (var admin = Servers.admin()) {
            admin.createTopics(List.of(new NewTopic("foreign.dlq", Optional.of(1), Optional.empty())))
                    .all()
                    .get();
        }
        var letters = new Topic("foreign.dlq");
        letters.send("any", Map.of(), "{}");

        assertThatIllegalStateException()
                .isThrownBy(() -> ReturnFailedMessages.returnAll(KAFKA.getBootstrapServers(), "foreign.dlq"));

        assertThat(letters.read()).hasSize(1);
    }

    /** Otherwise, the good one would return each time that a person runs the command. */
    @Test
    void nothingReturnsIfOneMessageOfTheBatchCannot() throws Exception {
        try (var admin = Servers.admin()) {
            admin.createTopics(List.of(
                            new NewTopic("mixed.dlq", Optional.of(1), Optional.empty()),
                            new NewTopic("mixed.events", Optional.of(1), Optional.empty())))
                    .all()
                    .get();
        }
        var letters = new Topic("mixed.dlq");
        letters.send("good", Map.of("dlq-topic", "mixed.events"), "{}");
        letters.send("bad", Map.of("dlq-topic", " "), "{}");

        assertThatIllegalStateException()
                .isThrownBy(() -> ReturnFailedMessages.returnAll(KAFKA.getBootstrapServers(), "mixed.dlq"));

        assertThat(new Topic("mixed.events").read()).isEmpty();
        assertThat(letters.read()).hasSize(2);
    }

    /** The client does not say it: it only returns no messages. */
    @Test
    @Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void endsIfKafkaStopsAnswering() {
        var partition = new TopicPartition("silent.dlq", 0);
        var node = new Node(1, "localhost", 1);
        try (var consumer = new MockConsumer<byte[], byte[]>("earliest");
                var producer = new MockProducer<byte[], byte[]>();
                var admin = Servers.admin()) {
            consumer.updatePartitions(
                    "silent.dlq",
                    List.of(new PartitionInfo("silent.dlq", 0, node, new Node[] {node}, new Node[] {node})));
            consumer.updateBeginningOffsets(Map.of(partition, 0L));
            consumer.updateEndOffsets(Map.of(partition, 1L));

            assertThatIllegalStateException()
                    .isThrownBy(() -> ReturnFailedMessages.returnAll(consumer, producer, admin, "silent.dlq"))
                    .withMessageContaining("stopped answering");
        }
    }

    /** Without this, a wrong name looks like a topic without messages. */
    @Test
    void aWrongNameIsAnError() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ReturnFailedMessages.returnAll(KAFKA.getBootstrapServers(), "wrong.dlq"))
                .withMessageContaining("wrong.dlq");
    }

    @Test
    void saysWhatItNeeds() {
        assertThatIllegalArgumentException().isThrownBy(() -> ReturnFailedMessages.main(new String[] {"kafka:9092"}));
    }
}
