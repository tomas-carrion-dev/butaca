package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.ReportStuckOrders;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class StuckOrdersJob {

    private final ReportStuckOrders reportStuckOrders;
    private final SingleRun singleRun = new SingleRun();

    StuckOrdersJob(ReportStuckOrders reportStuckOrders) {
        this.reportStuckOrders = reportStuckOrders;
    }

    @Scheduled(
            initialDelayString = "${butaca.booking.stuck-interval}",
            fixedRateString = "${butaca.booking.stuck-interval}")
    void run() {
        singleRun.run(reportStuckOrders::report);
    }
}
