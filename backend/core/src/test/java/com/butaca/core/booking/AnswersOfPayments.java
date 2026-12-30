package com.butaca.core.booking;

import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.messaging.OutgoingMessages;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Without Payments nobody declares its results, and the ones that a test gives must also go through Kafka. */
@TestConfiguration(proxyBeanMethods = false)
class AnswersOfPayments {

    @Bean
    OutgoingMessages paymentEvents() {
        return OutgoingMessages.to("payments.events")
                .with(
                        "PaymentAuthorized",
                        PaymentAuthorized.class,
                        PaymentAuthorized::headers,
                        message -> message.orderId().value())
                .with(
                        "PaymentDeclined",
                        PaymentDeclined.class,
                        PaymentDeclined::headers,
                        message -> message.orderId().value())
                .with(
                        "PaymentUnavailable",
                        PaymentUnavailable.class,
                        PaymentUnavailable::headers,
                        message -> message.orderId().value())
                .with(
                        "PaymentCaptured",
                        PaymentCaptured.class,
                        PaymentCaptured::headers,
                        message -> message.orderId().value())
                .with(
                        "PaymentCaptureFailed",
                        PaymentCaptureFailed.class,
                        PaymentCaptureFailed::headers,
                        message -> message.orderId().value())
                .with(
                        "PaymentVoided",
                        PaymentVoided.class,
                        PaymentVoided::headers,
                        message -> message.orderId().value())
                .with(
                        "PaymentRefunded",
                        PaymentRefunded.class,
                        PaymentRefunded::headers,
                        message -> message.orderId().value());
    }
}
