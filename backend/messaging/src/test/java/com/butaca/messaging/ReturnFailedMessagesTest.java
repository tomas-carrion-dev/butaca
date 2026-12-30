package com.butaca.messaging;

import static com.butaca.messaging.Servers.KAFKA;
import static com.butaca.messaging.Servers.LIMIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.awaitility.Awaitility.await;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class ReturnFailedMessagesTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void aReturnedMessageIsHandledOnceWithItsKeyAndHeaders(CapturedOutput output) throws Exception {
        try (var service = SeatService.start("returned")) {
            var topic = new Topic("returned.events");
            var letters = new Topic("returned.dlq");
            topic.waitFor(0);
            service.handler().behaviour = _ -> {
                throw new IllegalStateException("Fails on purpose");
            };
            var message = SeatTaken.any();
            topic.send(message, JSON.writeValueAsString(message));
            letters.waitFor(1);
            service.handler().behaviour = _ -> {};

            ReturnFailedMessages.main(new String[] {KAFKA.getBootstrapServers(), "returned.dlq"});

            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(service.handler().received).containsExactly(message));
            var sent = topic.read();
            assertThat(sent).hasSize(2).allSatisfy(copy -> {
                assertThat(copy.key()).isEqualTo(message.seat().toString());
                assertThat(copy.value()).isEqualTo(JSON.writeValueAsString(message));
                assertThat(Topic.headersOf(copy)).isEqualTo(Topic.headersOf(message, "SeatTaken"));
            });
            assertThat(output.getOut())
                    .contains("1 messages returned to their topics")
                    .doesNotContain(SeatTaken.SECRET);

            assertThat(letters.read()).isEmpty();
            assertThat(ReturnFailedMessages.returnAll(KAFKA.getBootstrapServers(), "returned.dlq"))
                    .isZero();
            assertThat(service.handler().received).hasSize(1);
        }
    }

    @Test
    void aMessageWithoutItsTopicStaysWhereItIs() throws Exception {
        try (var admin = Servers.admin()) {
            admin.createTopics(List.of(new NewTopic("foreign.dlq", Optional.of(1), Optional.empty())))
                    .all()
                    .get();
        }
        var letters = new Topic("foreign.dlq");
        letters.send("any", Map.of(), "{}");

        assertThatIllegalStateException()
                .isThrownBy(() -> ReturnFailedMessages.returnAll(KAFKA.getBootstrapServers(), "foreign.dlq"));

        assertThat(letters.read()).hasSize(1);
    }

    @Test
    void saysWhatItNeeds() {
        assertThatIllegalArgumentException().isThrownBy(() -> ReturnFailedMessages.main(new String[] {"kafka:9092"}));
    }
}
