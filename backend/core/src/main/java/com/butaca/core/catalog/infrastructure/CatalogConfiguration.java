package com.butaca.core.catalog.infrastructure;

import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.messaging.OutgoingMessages;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class CatalogConfiguration {

    @Bean
    OutgoingMessages showEvents() {
        return OutgoingMessages.to("catalog.show-events")
                .with(
                        "ShowPublished",
                        ShowPublished.class,
                        ShowPublished::headers,
                        message -> message.showId().value())
                .with(
                        "SalesPolicyChanged",
                        SalesPolicyChanged.class,
                        SalesPolicyChanged::headers,
                        message -> message.showId().value());
    }
}
