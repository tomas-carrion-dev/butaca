package com.butaca.core.booking.infrastructure;

import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.core.booking.application.BookingProperties;
import com.butaca.messaging.IncomingMessages;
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
    IncomingMessages bookingMessages(ShowPublishedListener shows, SalesPolicyChangedListener policies) {
        return IncomingMessages.of("booking", "catalog.show-events")
                .with("ShowPublished", ShowPublished.class, shows::on)
                .with("SalesPolicyChanged", SalesPolicyChanged.class, policies::on);
    }
}
