package com.butaca.core.booking.infrastructure;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.contracts.ticketing.TicketIssueFailed;
import com.butaca.contracts.ticketing.TicketsIssued;
import com.butaca.core.booking.application.BookingProperties;
import com.butaca.messaging.IncomingMessages;
import com.butaca.messaging.OutgoingMessages;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(BookingProperties.class)
@EnableScheduling
class BookingConfiguration {

    /** Everything that Booking receives. A service declares each group only once, so add the rest here. */
    @Bean
    IncomingMessages bookingMessages(
            ShowPublishedListener shows,
            SalesPolicyChangedListener policies,
            PaymentResultsListener payments,
            IssueResultsListener tickets) {
        return IncomingMessages.of("booking", "catalog.show-events", "payments.events", "ticketing.order-events")
                .with("ShowPublished", ShowPublished.class, shows::on)
                .with("SalesPolicyChanged", SalesPolicyChanged.class, policies::on)
                .with("PaymentAuthorized", PaymentAuthorized.class, payments::on)
                .with("PaymentDeclined", PaymentDeclined.class, payments::on)
                .with("PaymentUnavailable", PaymentUnavailable.class, payments::on)
                .with("PaymentCaptured", PaymentCaptured.class, payments::on)
                .with("PaymentCaptureFailed", PaymentCaptureFailed.class, payments::on)
                .with("PaymentVoided", PaymentVoided.class, payments::on)
                .with("PaymentRefunded", PaymentRefunded.class, payments::on)
                .with("TicketsIssued", TicketsIssued.class, tickets::on)
                .with("TicketIssueFailed", TicketIssueFailed.class, tickets::on);
    }

    @Bean
    OutgoingMessages paymentCommands() {
        return OutgoingMessages.to("booking.payment-commands")
                .with(
                        "AuthorizePayment",
                        AuthorizePayment.class,
                        AuthorizePayment::headers,
                        message -> message.orderId().value())
                .with(
                        "CapturePayment",
                        CapturePayment.class,
                        CapturePayment::headers,
                        message -> message.orderId().value())
                .with(
                        "VoidPayment",
                        VoidPayment.class,
                        VoidPayment::headers,
                        message -> message.orderId().value())
                .with(
                        "RefundPayment",
                        RefundPayment.class,
                        RefundPayment::headers,
                        message -> message.orderId().value());
    }

    @Bean
    OutgoingMessages orderEvents() {
        return OutgoingMessages.to("booking.order-events")
                .with(
                        "OrderConfirmed",
                        OrderConfirmed.class,
                        OrderConfirmed::headers,
                        message -> message.orderId().value());
    }
}
