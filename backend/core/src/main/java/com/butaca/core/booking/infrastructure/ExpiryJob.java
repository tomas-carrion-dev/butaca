package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.ExpireHolds;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class ExpiryJob {

    private final ExpireHolds expireHolds;

    ExpiryJob(ExpireHolds expireHolds) {
        this.expireHolds = expireHolds;
    }

    @Scheduled(
            initialDelayString = "${butaca.booking.sweep-interval}",
            fixedDelayString = "${butaca.booking.sweep-interval}")
    void run() {
        expireHolds.expire();
    }
}
