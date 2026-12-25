package com.butaca.core;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;
import org.springframework.stereotype.Component;

/** Carries the correlation id to another thread, so the logs of an asynchronous listener have it. */
@Component
class LogContextDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable task) {
        String id = MDC.get(CorrelationFilter.LOG_KEY);
        if (id == null) {
            return task;
        }
        return () -> {
            try (var _ = MDC.putCloseable(CorrelationFilter.LOG_KEY, id)) {
                task.run();
            }
        };
    }
}
