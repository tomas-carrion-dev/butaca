package com.butaca.core.programs;

import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * What was sent and nobody has handled yet. Every test that waits for the messages asks here.
 *
 * <p>A message leaves the registry of its program when Kafka confirms it, not when somebody handles it. So the
 * registries are not enough: what each consumer group has not handled counts too. The groups are the ones that
 * the programs declare, so nobody has to add them here.
 */
public final class MessagesOnTheirWay implements AutoCloseable {

    private final ModuleDatabases databases;
    private final List<ConsumerGroup> groups;

    public MessagesOnTheirWay(ModuleDatabases databases, List<? extends ConsumerGroup> groups) {
        this.databases = databases;
        this.groups = new CopyOnWriteArrayList<>(groups);
    }

    /** Of a program that started later. */
    void add(ConsumerGroup group) {
        groups.add(group);
    }

    /** One that receives messages from Kafka. */
    @FunctionalInterface
    public interface ConsumerGroup extends AutoCloseable {
        Progress progress();

        @Override
        default void close() {}
    }

    /**
     * Of a group, in all its topics.
     *
     * @param sent how many messages its topics have received
     * @param handled how many of them it has committed
     */
    public record Progress(String group, long sent, long handled) {}

    public List<String> all() {
        return pending("true");
    }

    /** Kafka does not say of which order a message is, so any message of a group counts. */
    public List<String> of(OrderId order) {
        return pending("strpos(serialized_event, ?) > 0", order.value().toString());
    }

    public List<String> of(ShowId show) {
        return pending("strpos(serialized_event, ?) > 0", show.value().toString());
    }

    public List<String> of(OrderId order, Class<?> type) {
        return pending(
                "strpos(serialized_event, ?) > 0 AND event_type = ?",
                order.value().toString(),
                type.getName());
    }

    /**
     * The groups are read before and after the registries. If they had nothing pending and received nothing
     * meanwhile, no message went from one program to another, so an empty registry stayed empty.
     */
    private List<String> pending(String condition, Object... parameters) {
        var before = progress();
        var published = databases.all().stream()
                .map(registry -> registry.sql("""
                                SELECT concat_ws(' ', 'message', event_type, status, completion_attempts)
                                FROM events.event_publication WHERE\s""" + condition)
                        .params(parameters)
                        .query(String.class)
                        .list())
                .flatMap(Collection::stream)
                .toList();
        var after = progress();
        var received = Stream.concat(before.stream(), after.stream())
                .filter(progress -> progress.handled() < progress.sent())
                .map(progress -> "not handled yet: " + progress);
        var moved = before.equals(after) ? Stream.<String>empty() : Stream.of("received meanwhile: " + after);
        return Stream.of(published.stream(), received, moved)
                .flatMap(messages -> messages)
                .toList();
    }

    private List<Progress> progress() {
        return groups.stream().map(ConsumerGroup::progress).toList();
    }

    @Override
    public void close() {
        groups.forEach(ConsumerGroup::close);
    }
}
