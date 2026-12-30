package com.butaca.messaging;

import static com.butaca.messaging.Servers.LIMIT;
import static com.butaca.messaging.Servers.POSTGRES;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.ConfigResource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class ReceivingTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String UNREADABLE = "{ \"attendee\": \"" + SeatTaken.SECRET + "\", \"seat\": broken";

    @Test
    void aRepeatedMessageArrivesWithTheSameIdAndCorrelationId() {
        try (var service = SeatService.start("repeated")) {
            var topic = new Topic("repeated.events");
            topic.waitFor(0);
            var message = SeatTaken.any();
            topic.send(message, JSON.writeValueAsString(message));
            topic.send(message, JSON.writeValueAsString(message));

            var handler = service.handler();
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(handler.received).containsExactly(message, message));
            assertThat(handler.correlationIds)
                    .containsOnly(message.headers().correlationId().toString());
        }
    }

    /** Not even the ones that it had already read together with the one that it is handling. */
    @Test
    void aServiceThatIsStoppingTakesNoOtherMessage() throws InterruptedException {
        var topic = new Topic("stopping.events");
        var messages = Stream.generate(SeatTaken::any).limit(10).toList();
        var beforeTheStop = messages.subList(0, 5);
        var allSent = new CountDownLatch(1);
        var holding = new CountDownLatch(1);
        var stopping = new CountDownLatch(1);
        var service = SeatService.start("stopping");
        topic.waitFor(0);
        var handler = service.handler();
        var start = service.context().getBean(MessagingStart.class);
        handler.behaviour = message -> {
            if (message.equals(messages.getFirst())) {
                // So that the consumer reads several of them at once
                waitFor(allSent);
            } else if (message.equals(beforeTheStop.getLast())) {
                holding.countDown();
                waitFor(stopping);
            }
        };
        messages.forEach(
                message -> topic.send("same", Topic.headersOf(message, "SeatTaken"), JSON.writeValueAsString(message)));
        allSent.countDown();
        waitFor(holding);

        var closing = Thread.ofPlatform().start(service::close);
        // It is already waiting for the consumer
        await().atMost(LIMIT).until(() -> !start.isRunning() && closing.getState() == Thread.State.TIMED_WAITING);
        stopping.countDown();
        closing.join();
        assertThat(handler.received).containsExactlyElementsOf(beforeTheStop);

        try (var next = SeatService.start("stopping")) {
            await().atMost(LIMIT)
                    .untilAsserted(() ->
                            assertThat(next.handler().received).containsExactlyElementsOf(messages.subList(5, 10)));
        }
    }

    /** A new version adds a field, and this one has an optional one that the example does not. */
    @Test
    void aStoredExampleIsStillRead() throws IOException {
        String example;
        try (var file = getClass().getResourceAsStream("/messages/SeatTaken.json")) {
            example = new String(file.readAllBytes(), UTF_8);
        }
        try (var service = SeatService.start("example")) {
            var topic = new Topic("example.events");
            topic.waitFor(0);
            topic.send("any", Map.of("message-type", "SeatTaken"), example);

            var received = service.handler().received;
            await().atMost(LIMIT).untilAsserted(() -> assertThat(received).hasSize(1));
            assertThat(received.getFirst().note()).isNull();
            assertThat(received.getFirst().id()).hasToString("019b6a3e-5f00-7000-8000-000000000001");
        }
    }

    @Test
    void whatCannotBeHandledGoesToTheDeadLettersAndTheRestIsHandled(CapturedOutput output) {
        var broken = SeatTaken.any();
        var good = SeatTaken.any();
        var topic = new Topic("broken.events");
        var letters = new Topic("broken.dlq");
        try (var service = SeatService.start("broken")) {
            topic.waitFor(0);
            service.handler().behaviour = message -> {
                if (message.id().equals(broken.id())) {
                    throw new IllegalStateException("Cannot seat " + message);
                }
            };
            topic.send("same", Topic.headersOf(broken, "SeatTaken"), UNREADABLE);
            topic.send("same", Topic.headersOf(broken, "com.example.Unknown"), JSON.writeValueAsString(broken));
            topic.send("same", Map.of(), UNREADABLE);
            topic.send("same", Topic.headersOf(broken, "SeatTaken"), "null");
            topic.send("same", Topic.headersOf(broken, "SeatTaken"), JSON.writeValueAsString(broken));
            topic.send("same", Topic.headersOf(good, "SeatTaken"), JSON.writeValueAsString(good));

            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.handler().received).containsExactly(good));
        }

        var found = letters.read();
        assertThat(found)
                .extracting(ConsumerRecord::value)
                .containsExactly(
                        UNREADABLE,
                        JSON.writeValueAsString(broken),
                        UNREADABLE,
                        "null",
                        JSON.writeValueAsString(broken));
        var origin = topic.read();
        for (int index = 0; index < found.size(); index++) {
            assertComesFrom(origin.get(index), found.get(index));
        }
        assertThat(found)
                .extracting(letter -> Topic.headersOf(letter).get("dlq-error"))
                .satisfiesExactly(
                        error -> assertThat(error).startsWith("unreadable message: tools.jackson"),
                        error -> assertThat(error).startsWith("unreadable message: unknown type"),
                        error -> assertThat(error).startsWith("unreadable message: unknown type"),
                        error -> assertThat(error).startsWith("unreadable message: empty message"),
                        error -> assertThat(error)
                                .startsWith("java.lang.IllegalStateException, at com.butaca.messaging.ReceivingTest"));
        assertThat(output.getAll()).doesNotContain(SeatTaken.SECRET);
        assertThat(output.getAll().lines().filter(line -> line.contains("is now in broken.dlq")))
                .hasSize(5)
                .allMatch(line -> line.contains(" ERROR "));
        assertThat(output.getAll().lines().filter(line -> line.startsWith("\tat ")))
                .isEmpty();

        startsWithThemInside(topic, letters);
    }

    private static void startsWithThemInside(Topic topic, Topic letters) {
        try (var service = SeatService.start("broken")) {
            var another = SeatTaken.any();
            topic.send("same", Topic.headersOf(another, "SeatTaken"), JSON.writeValueAsString(another));

            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.handler().received).containsExactly(another));
            assertThat(letters.read()).hasSize(5);
        }
    }

    private static void assertComesFrom(ConsumerRecord<?, ?> origin, ConsumerRecord<?, ?> letter) {
        assertThat(letter.key()).isEqualTo(origin.key());
        assertThat(Topic.headersOf(letter))
                .containsAllEntriesOf(Topic.headersOf(origin))
                .contains(
                        entry("dlq-topic", origin.topic()),
                        entry("dlq-partition", String.valueOf(origin.partition())),
                        entry("dlq-offset", String.valueOf(origin.offset())));
    }

    /** An error of the JVM would stop the consumer for ever, without another attempt. */
    @Test
    void anErrorOfAHandlerDoesNotStopTheConsumer() {
        try (var service = SeatService.start("fatal")) {
            var topic = new Topic("fatal.events");
            topic.waitFor(0);
            var broken = SeatTaken.any();
            var good = SeatTaken.any();
            service.handler().behaviour = message -> {
                if (message.equals(broken)) {
                    throw new NoClassDefFoundError("Fails on purpose");
                }
            };
            for (var message : List.of(broken, good)) {
                topic.send("same", Topic.headersOf(message, "SeatTaken"), JSON.writeValueAsString(message));
            }

            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.handler().received).containsExactly(good));
            assertThat(new Topic("fatal.dlq").read()).extracting(Topic::idOf).containsExactly(broken.id());
        }
    }

    @Test
    void withTheDatabaseStoppedNothingIsADeadLetterAndAllIsHandledWhenItIsBack(CapturedOutput output) {
        try (var service = SeatService.start("database")) {
            var topic = new Topic("database.events");
            topic.waitFor(0);
            var first = SeatTaken.any();
            var second = SeatTaken.any();
            Servers.stop(POSTGRES);
            try {
                topic.send(first, JSON.writeValueAsString(first));
                topic.send(second, JSON.writeValueAsString(second));
                // A message has three attempts of its own
                await().atMost(LIMIT.multipliedBy(2))
                        .untilAsserted(() ->
                                assertThat(output.getAll()).containsPattern("ERROR.*could not be handled 6 times"));
                assertThat(output.getAll())
                        .containsPattern("WARN.*could not be handled 3 times")
                        .doesNotContainPattern("ERROR.*could not be handled 3 times");
            } finally {
                Servers.startAgain(POSTGRES);
            }

            await().atMost(LIMIT)
                    .untilAsserted(
                            () -> assertThat(service.handler().received).containsExactlyInAnyOrder(first, second));
            assertThat(new Topic("database.dlq").read()).isEmpty();
            assertThat(output.getAll()).doesNotContain(SeatTaken.SECRET);
        }
    }

    @Test
    void aMessageCountsAsHandledOnlyAfterItsHandlerEnds() throws Exception {
        try (var service = SeatService.start("offset");
                var admin = Servers.admin()) {
            var topic = new Topic("offset.events");
            topic.waitFor(0);
            var started = new CountDownLatch(1);
            var end = new CountDownLatch(1);
            service.handler().behaviour = _ -> {
                started.countDown();
                awaitWithLimit(end);
            };
            var message = SeatTaken.any();
            topic.send(message, JSON.writeValueAsString(message));
            assertThat(started.await(LIMIT.toSeconds(), TimeUnit.SECONDS)).isTrue();
            var sent = topic.read().getFirst();
            var partition = new TopicPartition(sent.topic(), sent.partition());

            var offsets = admin.listConsumerGroupOffsets("offset");
            assertThat(offsets.partitionsToOffsetAndMetadata().get()).doesNotContainKey(partition);

            end.countDown();
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(admin.listConsumerGroupOffsets("offset")
                                    .partitionsToOffsetAndMetadata()
                                    .get())
                            .hasEntrySatisfying(
                                    partition,
                                    offset -> assertThat(offset.offset()).isOne()));
        }
    }

    /** The service that publishes creates the topic, and may start after the one that receives. */
    @Test
    void receivesFromATopicThatIsCreatedLater() throws Exception {
        try (var service = SeatService.start("order");
                var admin = Servers.admin()) {
            new Topic("order.events").waitFor(0);
            admin.createTopics(List.of(new NewTopic("order.late", Optional.of(6), Optional.empty())))
                    .all()
                    .get();
            var message = SeatTaken.any();
            new Topic("order.late").send(message, JSON.writeValueAsString(message));

            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.handler().received).containsExactly(message));
        }
    }

    @Test
    void theTopicsHaveTheirPartitionsAndTheDeadLettersDoNotExpire() throws Exception {
        try (var _ = SeatService.start("topics");
                var admin = Servers.admin()) {
            new Topic("topics.dlq").waitFor(0);
            var topics = admin.describeTopics(List.of("topics.events", "topics.dlq"))
                    .allTopicNames()
                    .get();
            var partitions = new HashMap<String, Integer>();
            topics.forEach(
                    (name, topic) -> partitions.put(name, topic.partitions().size()));
            assertThat(partitions).containsOnly(entry("topics.events", 6), entry("topics.dlq", 1));

            var letters = new ConfigResource(ConfigResource.Type.TOPIC, "topics.dlq");
            var settings = admin.describeConfigs(List.of(letters)).all().get().get(letters);
            assertThat(settings.get("retention.ms").value()).isEqualTo("-1");
        }
    }

    private static void awaitWithLimit(CountDownLatch latch) {
        try {
            assertThat(latch.await(LIMIT.toSeconds(), TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void waitFor(CountDownLatch event) {
        try {
            assertThat(event.await(LIMIT.toSeconds(), TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
