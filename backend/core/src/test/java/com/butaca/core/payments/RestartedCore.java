package com.butaca.core.payments;

import com.butaca.core.ButacaApplication;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.MetadataReaderFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Another instance of the application on the same database, without the probe. Its job runs by itself. */
final class RestartedCore {

    private RestartedCore() {}

    static ConfigurableApplicationContext start(PostgreSQLContainer postgres, ProviderSimulator simulator) {
        return new SpringApplicationBuilder(ButacaApplication.class, ReceivedResults.class)
                .web(WebApplicationType.NONE)
                .initializers(context ->
                        context.getBeanFactory().registerSingleton("withoutTestClasses", new WithoutTestClasses()))
                .run(
                        "--spring.datasource.url=" + postgres.getJdbcUrl(),
                        "--spring.datasource.username=" + postgres.getUsername(),
                        "--spring.datasource.password=" + postgres.getPassword(),
                        "--butaca.payments.provider-url=" + simulator.url(),
                        "--butaca.payments.reconciliation-interval=200ms");
    }

    /** Keeps the component scan away from the test classes, as in production. */
    private static class WithoutTestClasses extends TypeExcludeFilter {

        @Override
        public boolean match(MetadataReader reader, MetadataReaderFactory factory) {
            try {
                return reader.getResource().getURL().getPath().contains("/test-classes/");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof WithoutTestClasses;
        }

        @Override
        public int hashCode() {
            return WithoutTestClasses.class.hashCode();
        }
    }
}
