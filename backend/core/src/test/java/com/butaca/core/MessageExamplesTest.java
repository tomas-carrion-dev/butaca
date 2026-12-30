package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.catalog.CatalogTest;
import com.butaca.messaging.IncomingMessages;
import com.butaca.messaging.OutgoingMessages;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Every message that {@code core} declares has its example in {@code backend/contracts}. To add one, save there
 * what is sent, plus the field {@code addedLater}. Never edit one that exists.
 */
@CatalogTest
class MessageExamplesTest {

    private static final Path EXAMPLES = Path.of("../contracts/src/test/resources/messages");
    /** In every example, as if a newer version had sent it. */
    private static final String UNKNOWN_FIELD = "addedLater";

    @Autowired
    private List<OutgoingMessages> outgoing;

    @Autowired
    private List<IncomingMessages> incoming;

    @Autowired
    private JsonMapper json;

    @Test
    void whatIsSentIsLikeItsExample() {
        assertThat(outgoing.stream().flatMap(messages -> messages.routes().stream()))
                .isNotEmpty()
                .allSatisfy(route -> assertMatchesItsExample(route.type(), route.javaType()));
    }

    @Test
    void whatIsReceivedIsLikeItsExample() {
        assertThat(incoming.stream().flatMap(messages -> messages.handlers().entrySet().stream()))
                .isNotEmpty()
                .allSatisfy(handler -> assertMatchesItsExample(
                        handler.getKey(), handler.getValue().javaType()));
    }

    private void assertMatchesItsExample(String type, Class<?> javaType) {
        var file = EXAMPLES.resolve(type + ".json");
        assertThat(file).as("The example of " + type).exists();
        var example = (ObjectNode) json.readTree(file.toFile());
        assertThat(example.has(UNKNOWN_FIELD)).isTrue();

        var written = json.readTree(json.writeValueAsString(json.treeToValue(example, javaType)));

        assertThat(written).isEqualTo(example.without(UNKNOWN_FIELD));
    }
}
