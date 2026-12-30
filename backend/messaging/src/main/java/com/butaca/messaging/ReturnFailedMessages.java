package com.butaca.messaging;

import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toMap;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.RecordsToDelete;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.slf4j.LoggerFactory;

/**
 * A program that a person runs: it returns the messages of a dead-letter topic to the topics they came
 * from, with the same key, content and headers. How to run it is in infra/README.md.
 *
 * <p>It removes them from the dead-letter topic only after Kafka confirmed the copies. If it stops in the
 * middle, running it again repeats some messages, which every handler accepts.
 */
public final class ReturnFailedMessages {

    private static final Duration POLL = Duration.ofSeconds(1);

    /** About half a minute. A stopped Kafka is not an error for the client, which only returns nothing. */
    private static final int POLLS_WITHOUT_MESSAGES = 30;

    private ReturnFailedMessages() {}

    public static void main(String[] arguments) throws InterruptedException, ExecutionException {
        if (arguments.length != 2) {
            throw new IllegalArgumentException("Expected the address of Kafka and the dead-letter topic");
        }
        // Without the configuration of a service, the client writes everything that it does
        ((Logger) LoggerFactory.getLogger("org.apache.kafka")).setLevel(Level.WARN);
        System.out.println(returnAll(arguments[0], arguments[1]) + " messages returned to their topics");
    }

    /** Only the ones that are there when it starts: one that fails again waits for the next time. */
    static int returnAll(String address, String deadLetterTopic) throws InterruptedException, ExecutionException {
        Map<String, Object> connection = Map.of("bootstrap.servers", address);
        try (var consumer = new KafkaConsumer<>(connection, new ByteArrayDeserializer(), new ByteArrayDeserializer());
                var producer = new KafkaProducer<>(connection, new ByteArraySerializer(), new ByteArraySerializer());
                var admin = Admin.create(connection)) {
            return returnAll(consumer, producer, admin, deadLetterTopic);
        }
    }

    static int returnAll(
            Consumer<byte[], byte[]> consumer, Producer<byte[], byte[]> producer, Admin admin, String deadLetterTopic)
            throws InterruptedException, ExecutionException {
        var ends = goToTheBeginning(consumer, deadLetterTopic);
        int returned = 0;
        while (ends.entrySet().stream().anyMatch(end -> consumer.position(end.getKey()) < end.getValue())) {
            var letters = next(consumer);
            letters.removeIf(letter -> letter.offset() >= requireNonNull(ends.get(partitionOf(letter))));
            send(letters, producer);
            delete(letters, admin);
            returned += letters.size();
        }
        return returned;
    }

    private static List<ConsumerRecord<byte[], byte[]>> next(Consumer<byte[], byte[]> consumer) {
        for (int poll = 0; poll < POLLS_WITHOUT_MESSAGES; poll++) {
            var letters = new ArrayList<ConsumerRecord<byte[], byte[]>>();
            consumer.poll(POLL).forEach(letters::add);
            if (!letters.isEmpty()) {
                return letters;
            }
        }
        throw new IllegalStateException("Kafka stopped answering. Run it again: some messages may still be there");
    }

    private static Map<TopicPartition, Long> goToTheBeginning(Consumer<?, ?> consumer, String topic) {
        var partitions = consumer.partitionsFor(topic).stream()
                .map(partition -> new TopicPartition(topic, partition.partition()))
                .toList();
        if (partitions.isEmpty()) {
            throw new IllegalArgumentException("There is no topic " + topic);
        }
        consumer.assign(partitions);
        consumer.seekToBeginning(partitions);
        return consumer.endOffsets(partitions);
    }

    private static void send(List<ConsumerRecord<byte[], byte[]>> letters, Producer<byte[], byte[]> producer)
            throws InterruptedException, ExecutionException {
        // All of them before sending the first one, so that a wrong one leaves the batch as it was
        var originals = letters.stream().map(ReturnFailedMessages::original).toList();
        var confirmations = new ArrayList<Future<?>>();
        for (var original : originals) {
            confirmations.add(producer.send(original));
        }
        for (var confirmation : confirmations) {
            confirmation.get();
        }
    }

    private static ProducerRecord<byte[], byte[]> original(ConsumerRecord<byte[], byte[]> letter) {
        var topic = KafkaHeader.DEAD_LETTER_TOPIC.textIn(letter.headers());
        if (topic == null || topic.isBlank()) {
            throw new IllegalStateException("The message " + letter.offset() + " does not say its topic");
        }
        var message = new ProducerRecord<>(topic, letter.key(), letter.value());
        for (Header header : letter.headers()) {
            if (!KafkaHeader.isOfDeadLetters(header.key())) {
                message.headers().add(header);
            }
        }
        return message;
    }

    private static void delete(List<ConsumerRecord<byte[], byte[]>> letters, Admin admin)
            throws InterruptedException, ExecutionException {
        var next = new HashMap<TopicPartition, Long>();
        letters.forEach(letter -> next.put(partitionOf(letter), letter.offset() + 1));
        admin.deleteRecords(next.entrySet().stream()
                        .collect(toMap(Map.Entry::getKey, end -> RecordsToDelete.beforeOffset(end.getValue()))))
                .all()
                .get();
    }

    private static TopicPartition partitionOf(ConsumerRecord<?, ?> letter) {
        return new TopicPartition(letter.topic(), letter.partition());
    }
}
