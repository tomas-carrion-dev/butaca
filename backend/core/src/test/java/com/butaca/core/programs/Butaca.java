package com.butaca.core.programs;

import com.butaca.core.ButacaApplication;
import com.butaca.core.payments.ProviderSimulator;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.MetadataReaderFactory;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The programs that form Butaca, which one has each module, and their databases. Today all the modules are in
 * {@code core}. A service that leaves it changes only {@link #start}.
 */
public final class Butaca implements AutoCloseable {

    private final Map<ButacaModule, Program> programs = new EnumMap<>(ButacaModule.class);
    private final ModuleDatabases databases;
    private final MessagesOnTheirWay messages;
    /** The last one goes first. */
    private final Deque<AutoCloseable> opened = new ArrayDeque<>();

    /**
     * @param modules the database of each one. Two modules with the same database are in the same program
     * @param testBeans what the test needs inside the programs
     */
    private Butaca(
            Map<ButacaModule, Database> modules,
            ProviderSimulator simulator,
            List<Class<?>> testBeans,
            String... properties) {
        this.databases = new ModuleDatabases(modules.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey, module -> module.getValue().client())));
        this.messages = new MessagesOnTheirWay(databases, List.of());
        Set.copyOf(modules.values()).forEach(opened::addFirst);
        opened.addFirst(messages);
        try {
            Map<Database, Program> started = new HashMap<>();
            modules.forEach((module, database) -> programs.put(module, started.computeIfAbsent(database, _ -> {
                var program = new Program(() -> startCore(database, simulator, testBeans, properties));
                opened.addFirst(program);
                database.groupsOf(program.application()).forEach(messages::add);
                return program;
            })));
        } catch (RuntimeException | Error e) {
            try {
                close();
            } catch (RuntimeException another) {
                e.addSuppressed(another);
            }
            throw e;
        }
    }

    /**
     * In the database that the container already has. If another instance uses it, both share the data. The jobs
     * run by themselves.
     *
     * @param kafka the same one for the instances that share a database, and only for them. The context of the
     *     test is another instance, but it must not take the messages of these
     * @param properties such as {@code --butaca.booking.order-deadline=1m}
     */
    public static Butaca start(
            PostgreSQLContainer postgres,
            KafkaContainer kafka,
            ProviderSimulator simulator,
            List<Class<?>> testBeans,
            String... properties) {
        var database = Database.of(postgres, kafka);
        return new Butaca(
                Arrays.stream(ButacaModule.values()).collect(Collectors.toMap(Function.identity(), _ -> database)),
                simulator,
                testBeans,
                properties);
    }

    /** One {@code core} for each database, although each one is used only for its modules. */
    static Butaca startSeveral(
            Map<ButacaModule, Database> modules, ProviderSimulator simulator, List<Class<?>> testBeans) {
        return new Butaca(modules, simulator, testBeans);
    }

    private ConfigurableApplicationContext startCore(
            Database database, ProviderSimulator simulator, List<Class<?>> testBeans, String... properties) {
        var arguments = new ArrayList<>(database.arguments());
        arguments.add("--butaca.payments.provider-url=" + simulator.url());
        arguments.addAll(List.of(properties));
        return new SpringApplicationBuilder(ButacaApplication.class)
                .sources(testBeans.toArray(Class<?>[]::new))
                .web(WebApplicationType.NONE)
                .initializers(context -> {
                    var beans = context.getBeanFactory();
                    beans.registerSingleton("withoutTestClasses", new WithoutTestClasses());
                    beans.registerSingleton("moduleDatabases", databases);
                    beans.registerSingleton("messagesOnTheirWay", messages);
                })
                .run(arguments.toArray(String[]::new));
    }

    /** The one that has this module. Whoever stops it stops the other modules that it has. */
    public Program programOf(ButacaModule module) {
        return programs.get(module);
    }

    /** Each one once. */
    public Collection<Program> programs() {
        return Set.copyOf(programs.values());
    }

    public <T> T bean(ButacaModule module, Class<T> type) {
        return programOf(module).application().getBean(type);
    }

    /** They answer also while a program is stopped. */
    public ModuleDatabases databases() {
        return databases;
    }

    public MessagesOnTheirWay messagesOnTheirWay() {
        return messages;
    }

    /** Closes everything, also after a failure. */
    @Override
    public void close() {
        var failure = new IllegalStateException("Butaca did not close");
        for (var resource : opened) {
            try {
                resource.close();
            } catch (Exception e) {
                // The rest must close too
                failure.addSuppressed(e);
            }
        }
        if (failure.getSuppressed().length > 0) {
            throw failure;
        }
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
