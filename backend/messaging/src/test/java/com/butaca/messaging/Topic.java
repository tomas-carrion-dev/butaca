package com.butaca.messaging;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

/** A topic seen from outside, without the code under test. */
record Topic(String name) {

    /** All with the same key go to the same partition, in this order. */
    void send(String key, Map<String, String> headers, String content) {
        var message = new ProducerRecord<>(name, key, content);
        headers.forEach((header, value) -> message.headers().add(header, value.getBytes(UTF_8)));
        try (var producer = new KafkaProducer<>(connection(), new StringSerializer(), new StringSerializer())) {
            producer.send(message);
        }
    }

    void send(SeatTaken message, String content) {
        send(message.seat().toString(), headersOf(message, "SeatTaken"), content);
    }

    static Map<String, String> headersOf(SeatTaken message, String type) {
        return Map.of(
                "message-id", message.id().toString(),
                "message-type", type,
                "schema-version", "1",
                "occurred-at", message.headers().occurredAt().toString(),
                "correlation-id", message.headers().correlationId().toString());
    }

    /** Everything that is there now. */
    List<ConsumerRecord<String, String>> read() {
        try (var consumer = new KafkaConsumer<>(connection(), new StringDeserializer(), new StringDeserializer())) {
            var partitions = consumer.partitionsFor(name).stream()
                    .map(partition -> new TopicPartition(name, partition.partition()))
                    .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            var ends = consumer.endOffsets(partitions);
            var found = new ArrayList<ConsumerRecord<String, String>>();
            await().atMost(Servers.LIMIT).pollDelay(Duration.ZERO).until(() -> {
                consumer.poll(Duration.ofMillis(100)).forEach(found::add);
                return partitions.stream().allMatch(partition -> consumer.position(partition) >= ends.get(partition));
            });
            return found;
        }
    }

    List<ConsumerRecord<String, String>> waitFor(int messages) {
        return await().atMost(Servers.LIMIT).ignoreExceptions().until(this::read, found -> found.size() >= messages);
    }

    static Map<String, String> headersOf(ConsumerRecord<?, ?> message) {
        var headers = new LinkedHashMap<String, String>();
        message.headers().forEach(header -> headers.put(header.key(), new String(header.value(), UTF_8)));
        return headers;
    }

    static UUID idOf(ConsumerRecord<?, ?> message) {
        return UUID.fromString(headersOf(message).get("message-id"));
    }

    private static Map<String, Object> connection() {
        return Map.of("bootstrap.servers", Servers.KAFKA.getBootstrapServers());
    }
}
