package com.butaca.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.ConnectException;
import java.net.http.HttpConnectTimeoutException;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.transaction.CannotCreateTransactionException;

/** What is decided after each failure. The driver of PostgreSQL has the same class for all of its errors. */
@ExtendWith(OutputCaptureExtension.class)
class FailedDeliveriesTest {

    private static final Exception DATABASE_STOPPED = new SQLException(SeatTaken.SECRET, "57P01");
    private static final Exception CONSTRAINT = new SQLException(SeatTaken.SECRET, "23505");
    private static final TopicPartition PARTITION = new TopicPartition("seats", 0);

    private final KafkaOperations<Object, Object> kafka = mock();
    private final Consumer<?, ?> consumer = mock();
    private final MessageListenerContainer container = mock();
    private final FailedDeliveries deliveries = new FailedDeliveries(
            "group.dlq",
            kafka,
            new MessagingProperties(
                    Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofMillis(1), Duration.ofMillis(2), 3, 10));

    @BeforeEach
    void kafkaAnswers() {
        when(kafka.send(anyMessage())).thenReturn(CompletableFuture.completedFuture(null));
    }

    static Stream<Arguments> failures() {
        return Stream.of(
                Arguments.of(Failure.TRANSIENT, DATABASE_STOPPED),
                Arguments.of(Failure.TRANSIENT, new SQLException("connection", "08006")),
                Arguments.of(Failure.TRANSIENT, new SQLException("lock", "55P03")),
                Arguments.of(
                        Failure.TRANSIENT,
                        new CannotCreateTransactionException("pool", new SQLTransientConnectionException())),
                Arguments.of(Failure.TRANSIENT, new IllegalStateException(new ConnectException())),
                Arguments.of(Failure.TRANSIENT, new HttpConnectTimeoutException("provider")),
                Arguments.of(Failure.OF_THE_MESSAGE, CONSTRAINT),
                Arguments.of(Failure.OF_THE_MESSAGE, new SQLException("without state")),
                Arguments.of(Failure.OF_THE_MESSAGE, new IllegalStateException("unknown")),
                Arguments.of(Failure.UNREADABLE, new IllegalStateException(new UnreadableMessage("unknown type"))));
    }

    @ParameterizedTest
    @MethodSource("failures")
    void eachFailureHasItsKind(Failure kind, Exception error) {
        assertThat(Failure.of(error)).isEqualTo(kind);
    }

    @Test
    void aStoppedDatabaseDoesNotUseUpTheAttemptsOfAMessage() {
        fail(1, CONSTRAINT);
        fail(1, CONSTRAINT);
        for (int attempt = 0; attempt < 20; attempt++) {
            assertThat(fail(1, DATABASE_STOPPED)).isFalse();
        }

        verify(kafka, never()).send(anyMessage());
        assertThat(fail(1, CONSTRAINT)).isTrue();
    }

    @Test
    void aMessageThatFailsAfterTheDatabaseIsBackHasOnlyItsAttempts() {
        fail(1, DATABASE_STOPPED);

        assertThat(fail(1, CONSTRAINT)).isFalse();
        assertThat(fail(1, CONSTRAINT)).isFalse();
        assertThat(fail(1, CONSTRAINT)).isTrue();
        assertThat(fail(2, CONSTRAINT)).as("The next message has its own").isFalse();
    }

    @Test
    void aMessageIsNotLostIfTheDeadLettersCannotBeWritten(CapturedOutput output) {
        when(kafka.send(anyMessage()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException(SeatTaken.SECRET)))
                .thenReturn(CompletableFuture.completedFuture(null));

        assertThat(fail(1, new UnreadableMessage("unknown type"))).isFalse();
        assertThat(output.getAll()).contains("ERROR", "could not be sent to group.dlq");
        assertThat(fail(1, new UnreadableMessage("unknown type"))).isTrue();
    }

    @Test
    void anInterruptedThreadKeepsTheMessage() {
        when(kafka.send(anyMessage())).thenReturn(new CompletableFuture<>());
        Thread.currentThread().interrupt();

        assertThat(fail(1, new UnreadableMessage("unknown type"))).isFalse();

        assertThat(Thread.interrupted()).isTrue();
    }

    @Test
    void theLogsNeverHaveTheTextOfAnException(CapturedOutput output) {
        fail(1, CONSTRAINT);
        fail(1, DATABASE_STOPPED);
        deliveries.handleOtherException(CONSTRAINT, consumer, container, false);

        assertThat(output.getAll())
                .contains("java.sql.SQLException", "The consumer of group.dlq failed")
                .doesNotContain(SeatTaken.SECRET);
    }

    private static ProducerRecord<Object, Object> anyMessage() {
        return any();
    }

    /** @return if the message is over, so the consumer goes on with the next one */
    private boolean fail(long offset, Exception error) {
        var failed = new ConsumerRecord<Object, Object>("seats", 0, offset, null, null);
        failed.headers().add("message-id", UUID.randomUUID().toString().getBytes());
        var next = new ConsumerRecord<Object, Object>("seats", 0, offset + 1, null, null);
        var before = mockingDetails(consumer).getInvocations().size();
        try {
            deliveries.handleRemaining(error, List.of(failed, next), consumer, container);
            verify(consumer, atLeastOnce()).seek(PARTITION, offset + 1);
            return true;
        } catch (RuntimeException _) {
            assertThat(mockingDetails(consumer).getInvocations()).hasSize(before + 1);
            verify(consumer, atLeastOnce()).seek(PARTITION, offset);
            return false;
        }
    }
}
