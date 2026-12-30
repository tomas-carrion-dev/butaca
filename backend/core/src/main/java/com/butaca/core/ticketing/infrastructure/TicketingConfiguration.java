package com.butaca.core.ticketing.infrastructure;

import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.ticketing.TicketIssueFailed;
import com.butaca.contracts.ticketing.TicketsIssued;
import com.butaca.messaging.IncomingMessages;
import com.butaca.messaging.OutgoingMessages;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TicketingProperties.class)
class TicketingConfiguration {

    /** Everything that Ticketing receives. */
    @Bean
    IncomingMessages ticketingMessages(OrderConfirmedListener orders) {
        return IncomingMessages.of("ticketing", "booking.order-events")
                .with("OrderConfirmed", OrderConfirmed.class, orders::on);
    }

    @Bean
    OutgoingMessages issueResults() {
        return OutgoingMessages.to("ticketing.order-events")
                .with(
                        "TicketsIssued",
                        TicketsIssued.class,
                        TicketsIssued::headers,
                        message -> message.orderId().value())
                .with(
                        "TicketIssueFailed",
                        TicketIssueFailed.class,
                        TicketIssueFailed::headers,
                        message -> message.orderId().value());
    }
}
