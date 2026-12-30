package com.butaca.messaging;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultBackOffHandler;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.listener.SeekUtils;

/**
 * Decides what happens with a message that was not handled: another attempt or the dead-letter topic.
 *
 * <p>Not with {@code DefaultErrorHandler}, which chooses the wait from the class of the first failure. The
 * driver of PostgreSQL has one class for a stopped database and for a constraint, so a message could go to
 * the dead-letter topic because of the database, or block its partition for ever.
 */
final class FailedDeliveries implements CommonErrorHandler {

    private static final Logger LOG = LoggerFactory.getLogger(FailedDeliveries.class);

    private final String deadLetterTopic;
    private final KafkaOperations<Object, Object> kafka;
    private final MessagingProperties properties;

    /** At most one for each partition: the message that is failing now. */
    private final Map<TopicPartition, Attempts> failing = new ConcurrentHashMap<>();

    FailedDeliveries(String deadLetterTopic, KafkaOperations<Object, Object> kafka, MessagingProperties properties) {
        this.deadLetterTopic = deadLetterTopic;
        this.kafka = kafka;
        this.properties = properties;
    }

    @Override
    public boolean seeksAfterHandling() {
        return true;
    }

    /** @param pending the message that failed, and then the ones that were read with it */
    @Override
    public void handleRemaining(
            Exception error,
            List<ConsumerRecord<?, ?>> pending,
            Consumer<?, ?> consumer,
            MessageListenerContainer container) {
        // It makes the consumer read again what is pending, with the failed message or without it
        SeekUtils.seekOrRecover(
                error,
                pending,
                consumer,
                container,
                false,
                (failed, _) -> isOver(failed, error, container),
                logger(),
                KafkaException.Level.INFO);
    }

    /** @return if the message is already in the dead-letter topic. If not, it has waited for its next attempt */
    private boolean isOver(ConsumerRecord<?, ?> failed, Exception error, MessageListenerContainer container) {
        try (var _ = KafkaHeader.logContext(failed.headers())) {
            var partition = new TopicPartition(failed.topic(), failed.partition());
            var before = failing.get(partition);
            var attempts = (before == null || before.offset() != failed.offset()
                            ? new Attempts(failed.offset(), 0, 0)
                            : before)
                    .and(Failure.of(error));
            var wait = waitBeforeAnother(failed, error, attempts);
            if (wait.isZero()) {
                failing.remove(partition);
                return true;
            }
            failing.put(partition, attempts);
            new DefaultBackOffHandler().onNextBackOff(container, error, wait.toMillis());
            return false;
        }
    }

    /** Such as a commit that Kafka did not answer. The messages are delivered again, if they have to. */
    @Override
    public void handleOtherException(
            Exception error, Consumer<?, ?> consumer, MessageListenerContainer container, boolean batchListener) {
        LOG.warn("The consumer of {} failed: {}. It goes on", deadLetterTopic, Failure.describe(error));
    }

    /** Zero if there is no other attempt, because the message is already in the dead-letter topic. */
    private Duration waitBeforeAnother(ConsumerRecord<?, ?> failed, Exception error, Attempts attempts) {
        var failure = Failure.of(error);
        if (failure == Failure.TRANSIENT) {
            log(failed, error, attempts.transientOnes());
            return properties.growingWait().after(attempts.transientOnes());
        }
        if (failure == Failure.OF_THE_MESSAGE && attempts.ofTheMessage() < properties.attemptsPerMessage()) {
            LOG.warn("{} failed: {}. It will be delivered again", nameOf(failed), Failure.describe(error));
            return properties.growingWait().after(attempts.ofTheMessage());
        }
        return sendToDeadLetters(failed, error)
                ? Duration.ZERO
                : properties.growingWait().after(attempts.ofTheMessage());
    }

    private void log(ConsumerRecord<?, ?> failed, Exception error, int failures) {
        // A person may have to act: the messages behind this one also wait
        LOG.atLevel(failures >= properties.attemptsBeforeAlert() ? Level.ERROR : Level.WARN)
                .log(
                        "{} could not be handled {} times: {}. It will be delivered again",
                        nameOf(failed),
                        failures,
                        Failure.describe(error));
    }

    private boolean sendToDeadLetters(ConsumerRecord<?, ?> failed, Exception error) {
        var letter = new ProducerRecord<Object, Object>(deadLetterTopic, null, failed.key(), failed.value());
        failed.headers().forEach(letter.headers()::add);
        KafkaHeader.DEAD_LETTER_TOPIC.addTo(letter.headers(), failed.topic());
        KafkaHeader.DEAD_LETTER_PARTITION.addTo(letter.headers(), failed.partition());
        KafkaHeader.DEAD_LETTER_OFFSET.addTo(letter.headers(), failed.offset());
        KafkaHeader.DEAD_LETTER_ERROR.addTo(letter.headers(), Failure.describe(error));
        try {
            kafka.send(letter).get();
            LOG.error("{} is now in {}: {}", nameOf(failed), deadLetterTopic, Failure.describe(error));
            return true;
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | RuntimeException e) {
            LOG.error(
                    "{} could not be sent to {}: {}. It blocks its partition until it can",
                    nameOf(failed),
                    deadLetterTopic,
                    Failure.describe(e));
        }
        return false;
    }

    /** Never its key, type or content: with an unreadable message, anything could be there. */
    private static String nameOf(ConsumerRecord<?, ?> message) {
        return "Message %s of %s-%d@%d"
                .formatted(
                        KafkaHeader.MESSAGE_ID
                                .idIn(message.headers())
                                .map(Object::toString)
                                .orElse("without id"),
                        message.topic(),
                        message.partition(),
                        message.offset());
    }

    private record Attempts(long offset, int ofTheMessage, int transientOnes) {

        /** Each kind has its own count: a stopped database does not use up the attempts of a message. */
        Attempts and(Failure failure) {
            return failure == Failure.TRANSIENT
                    ? new Attempts(offset, ofTheMessage, transientOnes + 1)
                    : new Attempts(offset, ofTheMessage + 1, transientOnes);
        }
    }
}
