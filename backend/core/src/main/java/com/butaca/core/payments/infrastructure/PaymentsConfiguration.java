package com.butaca.core.payments.infrastructure;

import com.butaca.core.payments.application.PaymentsProperties;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PaymentsProperties.class)
@EnableScheduling
class PaymentsConfiguration {

    /** Only for whoever asks for it by name, so it never competes with the clock of another module. */
    @Bean(defaultCandidate = false)
    Clock paymentsClock() {
        return Clock.systemUTC();
    }
}
