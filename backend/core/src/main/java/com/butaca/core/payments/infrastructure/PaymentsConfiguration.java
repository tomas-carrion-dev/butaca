package com.butaca.core.payments.infrastructure;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.messaging.IncomingMessages;
import com.butaca.messaging.OutgoingMessages;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PaymentsProperties.class)
@EnableScheduling
class PaymentsConfiguration {

    private static final String RESULTS = "payments.events";

    /** Everything that Payments receives. */
    @Bean
    IncomingMessages paymentMessages(PaymentCommandListener commands) {
        return IncomingMessages.of("payments", "booking.payment-commands")
                .with("AuthorizePayment", AuthorizePayment.class, commands::on)
                .with("CapturePayment", CapturePayment.class, commands::on)
                .with("VoidPayment", VoidPayment.class, commands::on)
                .with("RefundPayment", RefundPayment.class, commands::on);
    }

    @Bean
    OutgoingMessages authorizationResults() {
        return OutgoingMessages.to(RESULTS)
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
                        message -> message.orderId().value());
    }

    @Bean
    OutgoingMessages resultsAfterTheAuthorization() {
        return OutgoingMessages.to(RESULTS)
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

    /** Only for whoever asks for it by name, so it never competes with the clock of another module. */
    @Bean(defaultCandidate = false)
    Clock paymentsClock() {
        return Clock.systemUTC();
    }
}
