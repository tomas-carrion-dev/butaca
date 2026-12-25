package com.butaca.provider;

import java.util.TimeZone;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
public class ProviderSimulatorApplication {

    public static void main(String[] args) {
        start(args);
    }

    /** Also for the tests of other modules, where another application has its own application.yaml. */
    public static ConfigurableApplicationContext start(String... args) {
        // The PostgreSQL driver sends this zone when it connects, and the server rejects old aliases
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        return new SpringApplicationBuilder(ProviderSimulatorApplication.class)
                .properties("spring.config.name=provider-simulator")
                .run(args);
    }
}
