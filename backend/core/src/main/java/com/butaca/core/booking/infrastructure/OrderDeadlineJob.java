package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.ApplyOrderDeadlines;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class OrderDeadlineJob {

    private final ApplyOrderDeadlines applyOrderDeadlines;
    private final SingleRun singleRun = new SingleRun();

    OrderDeadlineJob(ApplyOrderDeadlines applyOrderDeadlines) {
        this.applyOrderDeadlines = applyOrderDeadlines;
    }

    @Scheduled(
            initialDelayString = "${butaca.booking.deadline-interval}",
            fixedRateString = "${butaca.booking.deadline-interval}")
    void run() {
        singleRun.run(applyOrderDeadlines::apply);
    }
}
