package com.butaca.messaging;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

/** Carries the correlation id to another thread, so the logs of an asynchronous listener have it. */
class LogContextDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable task) {
        String id = MDC.get(KafkaHeader.LOG_KEY);
        if (id == null) {
            return task;
        }
        return () -> {
            try (var _ = MDC.putCloseable(KafkaHeader.LOG_KEY, id)) {
                task.run();
            }
        };
    }
}
