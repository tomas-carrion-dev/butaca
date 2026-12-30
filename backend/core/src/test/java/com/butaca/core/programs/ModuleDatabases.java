package com.butaca.core.programs;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Where to read the tables of each module. Only the modules that a test runs for real are here. */
public class ModuleDatabases {

    private final Map<ButacaModule, JdbcClient> clients;

    public ModuleDatabases(Map<ButacaModule, JdbcClient> clients) {
        this.clients = Map.copyOf(clients);
    }

    /** All the modules in one database. */
    public static ModuleDatabases together(JdbcClient jdbc) {
        return new ModuleDatabases(
                Arrays.stream(ButacaModule.values()).collect(Collectors.toMap(Function.identity(), _ -> jdbc)));
    }

    /** The same databases, for a test that does not run the other modules. */
    public ModuleDatabases only(ButacaModule... modules) {
        return new ModuleDatabases(Arrays.stream(modules).collect(Collectors.toMap(Function.identity(), this::of)));
    }

    public JdbcClient of(ButacaModule module) {
        var client = clients.get(module);
        if (client == null) {
            throw new IllegalArgumentException("This test does not run " + module);
        }
        return client;
    }

    public Set<ButacaModule> modules() {
        return clients.keySet();
    }

    /** Each database once, however many modules it has. */
    Collection<JdbcClient> all() {
        return List.copyOf(Set.copyOf(clients.values()));
    }
}
