package com.butaca.messaging;

import org.springframework.modulith.events.core.EventSerializer;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes and reads the messages of the registry as Modulith does by itself, except for two things. It accepts the
 * fields that it does not know, as the messages of Kafka do. And it changes the error of a message that cannot be
 * read. The one of Jackson has a part of the message, such as a name or the payment token, and Modulith
 * reads every unfinished message when the service stops: Spring writes that error in the logs.
 */
final class RegistrySerializer implements EventSerializer {

    private final JsonMapper json;

    RegistrySerializer(JsonMapper json) {
        this.json = json;
    }

    @Override
    public Object serialize(Object message) {
        return json.writeValueAsString(message);
    }

    @Override
    public <T> T deserialize(Object serialized, Class<T> type) {
        try {
            return json.readerFor(type)
                    // A service can be strict with its HTTP requests, but a newer version can add a field here
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(serialized.toString());
        } catch (JacksonException e) {
            throw new UnreadableMessage(e.getClass().getName());
        }
    }
}
