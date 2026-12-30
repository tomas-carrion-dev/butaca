package com.butaca.contracts;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Kafka keeps messages of earlier versions. Each file is one of them, with a field that nobody knows, and must
 * be read for ever. Never edit one to make this pass: that change needs a new message type.
 */
class StoredExamplesTest {

    private static final Path EXAMPLES = Path.of("src/test/resources/messages");

    static Stream<Path> files() throws IOException {
        return Files.list(EXAMPLES);
    }

    @ParameterizedTest
    @MethodSource("files")
    void canStillBeRead(Path file) {
        var name = file.getFileName().toString().replace(".json", "");
        var expected = Examples.messages()
                .filter(message -> message.getClass().getSimpleName().equals(name))
                .toList();
        assertThat(expected).as("In Examples").isNotEmpty();

        var stored =
                JsonMapper.shared().readValue(file.toFile(), expected.getFirst().getClass());

        assertThat(expected).contains(stored);
    }
}
