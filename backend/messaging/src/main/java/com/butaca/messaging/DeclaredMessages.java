package com.butaca.messaging;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;

/** Everything that the service sends and receives. */
record DeclaredMessages(List<OutgoingMessages> outgoing, List<IncomingMessages> incoming) {

    /** Enough for the consumers of several instances. It can grow later, but the keys then change place. */
    private static final int PARTITIONS = 6;

    DeclaredMessages {
        var groups = incoming.stream().map(IncomingMessages::group).toList();
        if (Set.copyOf(groups).size() < groups.size()) {
            // Each one would send the types of the other to the dead letters
            throw new IllegalStateException(
                    "Declare what each consumer group receives only once. The groups are " + groups);
        }
    }

    /** The ones that this service creates: where it publishes, and its dead letters. */
    List<NewTopic> topics() {
        return Stream.concat(
                        outgoing.stream()
                                .map(OutgoingMessages::topic)
                                .distinct()
                                .map(topic -> new NewTopic(topic, Optional.of(PARTITIONS), Optional.empty())),
                        incoming.stream().map(messages -> deadLetterTopic(messages.deadLetterTopic())))
                .toList();
    }

    /** Its messages wait for a person, so they do not expire. */
    private static NewTopic deadLetterTopic(String name) {
        return new NewTopic(name, Optional.of(1), Optional.empty())
                .configs(Map.of(TopicConfig.RETENTION_MS_CONFIG, "-1"));
    }
}
