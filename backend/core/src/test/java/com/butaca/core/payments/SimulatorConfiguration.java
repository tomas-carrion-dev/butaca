package com.butaca.core.payments;

import com.butaca.core.payments.application.PaymentProvider;
import java.sql.SQLException;
import java.time.Clock;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Starts the simulator before the application, and puts the probe and the clock of the tests in it. */
@TestConfiguration(proxyBeanMethods = false)
class SimulatorConfiguration {

    @Bean
    ProviderSimulator providerSimulator(PostgreSQLContainer postgres) throws SQLException {
        return new ProviderSimulator(postgres);
    }

    @Bean
    DynamicPropertyRegistrar simulatorAddress(ProviderSimulator simulator) {
        return registry -> registry.add("butaca.payments.provider-url", simulator::url);
    }

    @Bean
    static BeanPostProcessor testDoubles() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                return switch (bean) {
                    case PaymentProvider provider -> new ProviderProbe(provider);
                    case Clock clock when name.equals("paymentsClock") -> new PausableClock(clock);
                    default -> bean;
                };
            }
        };
    }
}
