package com.butaca.messaging;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.listener.MessageListenerContainer;

/**
 * Creates the topics and then starts the consumers, so a dead-letter topic exists before it is needed.
 * In another thread and with as many attempts as it takes: a service also starts while Kafka is stopped.
 */
final class MessagingStart implements SmartLifecycle {

    private static final Logger LOG = LoggerFactory.getLogger(MessagingStart.class);
    private static final Duration BETWEEN_ATTEMPTS = Duration.ofSeconds(2);

    private final KafkaAdmin admin;
    private final List<NewTopic> topics;
    private final List<? extends MessageListenerContainer> consumers;

    /** Open while this runs. A new one for each start. */
    private volatile CountDownLatch stopped = new CountDownLatch(0);

    MessagingStart(KafkaAdmin admin, List<NewTopic> topics, List<? extends MessageListenerContainer> consumers) {
        this.admin = admin;
        this.topics = topics;
        this.consumers = consumers;
    }

    @Override
    public void start() {
        var thisStart = new CountDownLatch(1);
        stopped = thisStart;
        Thread.ofVirtual().name("messaging-start").start(() -> tryUntilItStarts(thisStart));
    }

    @Override
    public void stop() {
        synchronized (consumers) {
            stopped.countDown();
        }
        consumers.forEach(MessageListenerContainer::stop);
    }

    @Override
    public boolean isRunning() {
        return stopped.getCount() > 0;
    }

    private void tryUntilItStarts(CountDownLatch stop) {
        try {
            while (!createTopicsAndStart(stop) && !stop.await(BETWEEN_ATTEMPTS.toMillis(), TimeUnit.MILLISECONDS)) {
                LOG.debug("Another attempt to reach Kafka");
            }
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean createTopicsAndStart(CountDownLatch stop) {
        try {
            admin.createOrModifyTopics(topics.toArray(NewTopic[]::new));
            synchronized (consumers) {
                if (stop.getCount() > 0) {
                    consumers.forEach(MessageListenerContainer::start);
                }
            }
            return true;
        } catch (RuntimeException e) {
            LOG.warn("The topics are not ready: {}. Nothing is received until they are", Failure.describe(e));
            return false;
        }
    }
}
