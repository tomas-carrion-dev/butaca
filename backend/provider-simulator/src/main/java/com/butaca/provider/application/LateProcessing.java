package com.butaca.provider.application;

import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

/** Processes a request some time after it arrives. Nobody waits for its result. */
@Component
class LateProcessing {

    private final TaskScheduler scheduler;
    private final SimulatorProperties properties;
    private final ProcessOperation processOperation;

    LateProcessing(TaskScheduler scheduler, SimulatorProperties properties, ProcessOperation processOperation) {
        this.scheduler = scheduler;
        this.properties = properties;
        this.processOperation = processOperation;
    }

    void schedule(OperationRequest request) {
        scheduler.schedule(
                () -> processOperation.process(request),
                scheduler.getClock().instant().plus(properties.lateProcessing()));
    }
}
