package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;

/** Which failed messages are delivered again, and what is logged. */
@ExtendWith(OutputCaptureExtension.class)
class FailedMessagesJobTest {

    private static final EventsProperties PROPERTIES =
            new EventsProperties(Duration.ofSeconds(5), Duration.ofSeconds(2), Duration.ofMinutes(5), 10);

    private final List<ResubmissionOptions> runs = new ArrayList<>();

    @ParameterizedTest
    @CsvSource({"1, 2", "2, 4", "3, 8", "8, 256", "9, 300", "10, 300", "2000000000, 300"})
    void theWaitDoublesUpToALimit(int failures, long seconds) {
        assertThat(PROPERTIES.waitAfter(failures)).isEqualTo(Duration.ofSeconds(seconds));

        var filter = run().getFilter();

        assertThat(filter.test(message(failures, Duration.ofSeconds(seconds - 1))))
                .isFalse();
        assertThat(filter.test(message(failures, Duration.ofSeconds(seconds + 1))))
                .isTrue();
    }

    @Test
    void onlyTheOnesWithManyFailuresAreErrors(CapturedOutput output) {
        var filter = run().getFilter();
        filter.test(message(9, Duration.ofHours(1)));
        filter.test(message(10, Duration.ZERO));
        assertThat(output.getAll()).doesNotContain("ERROR");

        var failing = message(10, Duration.ofHours(1));
        filter.test(failing);

        assertThat(output.getAll())
                .contains("ERROR", failing.getIdentifier().toString(), String.class.getName(), "10 times")
                .doesNotContain("Fictional Attendee");
    }

    /** Such as one that an older version saved. Otherwise it would stop the whole run each time. */
    @Test
    void anUnreadableMessageIsReportedToo(CapturedOutput output) {
        var unreadable = message(10, Duration.ofHours(1));
        when(unreadable.getEvent()).thenThrow(new IllegalArgumentException("Fictional Attendee"));

        assertThat(run().getFilter().test(unreadable)).isTrue();

        assertThat(output.getAll())
                .contains("ERROR", unreadable.getIdentifier().toString(), "unreadable")
                .doesNotContain("Fictional Attendee");
    }

    @Test
    void doesNotStartWhileTheRunBeforeGoesOn() {
        FailedEventPublications publications = mock();
        var job = new FailedMessagesJob(publications, PROPERTIES);
        doAnswer(call -> {
                    runs.add(call.getArgument(0));
                    if (runs.size() == 1) {
                        job.run();
                    }
                    return null;
                })
                .when(publications)
                .resubmit(any());

        job.run();
        assertThat(runs).hasSize(1);

        job.run();
        assertThat(runs).hasSize(2);
    }

    private ResubmissionOptions run() {
        FailedEventPublications publications = mock();
        doAnswer(call -> runs.add(call.getArgument(0))).when(publications).resubmit(any());
        new FailedMessagesJob(publications, PROPERTIES).run();
        return runs.getLast();
    }

    private static EventPublication message(int failures, Duration age) {
        EventPublication message = mock();
        when(message.getIdentifier()).thenReturn(UUID.randomUUID());
        when(message.getEvent()).thenReturn("Fictional Attendee");
        when(message.getCompletionAttempts()).thenReturn(failures);
        when(message.getLastPublicationDate()).thenReturn(Instant.now().minus(age));
        return message;
    }
}
