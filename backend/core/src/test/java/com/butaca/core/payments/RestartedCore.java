package com.butaca.core.payments;

import com.butaca.core.ButacaApplication;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.MetadataReaderFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Another instance of the application on the same database, without the probe. Its jobs run by themselves. */
public final class RestartedCore {

    private RestartedCore() {}

    /**
     * @param testBeans what the test needs inside the application
     * @param properties such as {@code --butaca.booking.order-deadline=1m}
     */
    public static ConfigurableApplicationContext start(
            PostgreSQLContainer postgres, ProviderSimulator simulator, List<Class<?>> testBeans, String... properties) {
        var arguments = new ArrayList<>(List.of(
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword(),
                "--butaca.payments.provider-url=" + simulator.url()));
        arguments.addAll(List.of(properties));
        return new SpringApplicationBuilder(ButacaApplication.class)
                .sources(testBeans.toArray(Class<?>[]::new))
                .web(WebApplicationType.NONE)
                .initializers(context ->
                        context.getBeanFactory().registerSingleton("withoutTestClasses", new WithoutTestClasses()))
                .run(arguments.toArray(String[]::new));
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
