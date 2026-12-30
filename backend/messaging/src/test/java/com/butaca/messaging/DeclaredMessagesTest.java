package com.butaca.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.List;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class DeclaredMessagesTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void aTypeHasOnlyOneHandler() {
        var incoming = IncomingMessages.of("group", "seats").with("SeatTaken", SeatTaken.class, _ -> {});

        assertThatIllegalArgumentException().isThrownBy(() -> incoming.with("SeatTaken", String.class, _ -> {}));
    }

    @Test
    void aTypeGoesToOnlyOneTopic() {
        var one = OutgoingMessages.to("one").with("SeatTaken", SeatTaken.class, SeatTaken::headers, SeatTaken::seat);
        var two = new OutgoingMessages("two", one.routes());

        assertThatIllegalStateException().isThrownBy(() -> new OutgoingRoutes(List.of(one, two), JSON));
    }

    /** Modulith writes the text of this exception in the logs. */
    @Test
    void aMessageThatCannotBeWrittenIsInTheLogsWithoutItsContent(CapturedOutput output) {
        var outgoing = OutgoingMessages.to("broken")
                .with(
                        "Broken",
                        Broken.class,
                        _ -> SeatTaken.any().headers(),
                        _ -> SeatTaken.any().seat());
        var configuration = OutgoingRoutes.asConfiguration(() -> new OutgoingRoutes(List.of(outgoing), JSON));

        assertThatIllegalStateException()
                .isThrownBy(() -> configuration.map(new Broken()))
                .withMessageContaining("cannot be written")
                .withMessageNotContaining(SeatTaken.SECRET)
                .withNoCause();
        assertThat(output.getAll()).contains("ERROR", "Broken").doesNotContain(SeatTaken.SECRET);
    }

    /** It could be anything, also a line that looks like another log. */
    @Test
    void onlyAnIdentifierReachesTheLogs() {
        var headers = new RecordHeaders();
        KafkaHeader.CORRELATION_ID.addTo(headers, "not an identifier");

        try (var _ = KafkaHeader.logContext(headers)) {
            assertThat(MDC.get("correlationId")).isNull();
        }
    }

    @Test
    void theCorrelationIdLeavesTheLogsAtTheEnd() {
        var headers = new RecordHeaders();
        var id = SeatTaken.any().id();
        KafkaHeader.CORRELATION_ID.addTo(headers, id);

        try (var _ = KafkaHeader.logContext(headers)) {
            assertThat(MDC.get("correlationId")).isEqualTo(id.toString());
        }

        assertThat(MDC.get("correlationId")).isNull();
    }

    static final class Broken {

        public String getAttendee() {
            throw new IllegalStateException(SeatTaken.SECRET);
        }
    }
}
