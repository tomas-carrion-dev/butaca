package com.butaca.core.payments.infrastructure;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.core.payments.application.PaymentResults;
import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.shared.OrderId;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class PublishedPaymentResults implements PaymentResults {

    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;

    PublishedPaymentResults(ApplicationEventPublisher events, JdbcClient jdbc) {
        this.events = events;
        this.jdbc = jdbc;
    }

    @Override
    public void publish(PaymentResult result, OrderId order, UUID correlationId) {
        var headers = headers(correlationId);
        events.publishEvent(
                switch (result) {
                    case AUTHORIZED -> new PaymentAuthorized(headers, order);
                    case DECLINED -> new PaymentDeclined(headers, order);
                    case UNAVAILABLE -> new PaymentUnavailable(headers, order);
                    case CAPTURED -> new PaymentCaptured(headers, order);
                    case CAPTURE_FAILED -> new PaymentCaptureFailed(headers, order);
                    case VOIDED -> new PaymentVoided(headers, order);
                    case REFUNDED -> new PaymentRefunded(headers, order);
                });
    }

    private MessageHeaders headers(UUID correlationId) {
        return jdbc.sql("SELECT uuidv7() AS message_id, now() AS occurred_at")
                .query((row, _) -> new MessageHeaders(
                        row.getObject("message_id", UUID.class),
                        row.getTimestamp("occurred_at").toInstant(),
                        correlationId))
                .single();
    }
}
