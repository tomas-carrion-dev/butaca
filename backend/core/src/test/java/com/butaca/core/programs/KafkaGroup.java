package com.butaca.core.programs;

import com.butaca.core.programs.MessagesOnTheirWay.ConsumerGroup;
import com.butaca.core.programs.MessagesOnTheirWay.Progress;
import com.butaca.messaging.IncomingMessages;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.ListOffsetsResult.ListOffsetsResultInfo;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.TopicPartition;
import org.testcontainers.kafka.KafkaContainer;

/** What a program declares that it receives, asked to its Kafka. It answers also while the program is stopped. */
public final class KafkaGroup implements ConsumerGroup {

    private static final int LIMIT_IN_SECONDS = 20;

    private final Admin admin;
    private final String name;
    private final List<String> topics;

    public KafkaGroup(KafkaContainer kafka, IncomingMessages declared) {
        this.admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()));
        this.name = declared.group();
        this.topics = declared.topics();
    }

    @Override
    public Progress progress() {
        // First what it has handled: what arrives between the readings counts as not handled
        long committed = answer(admin.listConsumerGroupOffsets(name).partitionsToOffsetAndMetadata()).values().stream()
                .mapToLong(OffsetAndMetadata::offset)
                .sum();
        long sent = topics.stream().mapToLong(this::messagesIn).sum();
        // The group goes on after sending a message to the dead letters, but nobody has handled it
        return new Progress(name, sent, committed - messagesIn(name + ".dlq"));
    }

    /** All the ones that it has received. None if it does not exist, because its program has not started. */
    private long messagesIn(String topic) {
        if (!answer(admin.listTopics().names()).contains(topic)) {
            return 0;
        }
        var ends = answer(admin.describeTopics(List.of(topic)).allTopicNames()).get(topic).partitions().stream()
                .collect(Collectors.toMap(
                        partition -> new TopicPartition(topic, partition.partition()), _ -> OffsetSpec.latest()));
        return answer(admin.listOffsets(ends).all()).values().stream()
                .mapToLong(ListOffsetsResultInfo::offset)
                .sum();
    }

    private static <T> T answer(KafkaFuture<T> asked) {
        try {
            return asked.get(LIMIT_IN_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Kafka did not answer", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Kafka did not answer", e);
        }
    }

    @Override
    public void close() {
        admin.close();
    }
}
