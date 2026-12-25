package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.type;
import static org.awaitility.Awaitility.await;

import com.butaca.core.PostgresTestConfiguration;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

@SpringBootTest(properties = "butaca.booking.sweep-interval=100ms")
@Import({PostgresTestConfiguration.class, BookingScenario.class})
class ExpiryJobTest {

    /** Otherwise it would also run once in the tests that set a long interval to keep it away. */
    @Test
    void waitsOneIntervalBeforeTheFirstRun(@Autowired ScheduledTaskHolder scheduled) {
        assertThat(scheduled.getScheduledTasks())
                .extracting(ScheduledTask::getTask)
                .filteredOn(FixedDelayTask.class::isInstance)
                // Modulith has another one
                .filteredOn(task -> task.toString().contains("ExpiryJob"))
                .singleElement(type(FixedDelayTask.class))
                .extracting(FixedDelayTask::getInitialDelayDuration)
                .isEqualTo(Duration.ofMillis(100));
    }

    @Test
    void returnsThePlacesOnItsOwn(@Autowired BookingScenario scenario) {
        var show = scenario.create(aShow().generalAdmission(10));
        var section = show.sections().getFirst().id();

        // Twice, because the job must keep running
        for (int quantity = 1; quantity <= 2; quantity++) {
            var request = request(show, quantity);
            scenario.endTimeOf(scenario.hold(request));

            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(scenario.held(section)).isZero());
            assertThat(scenario.tickets(request.buyer(), show.id())).isZero();
        }
    }
}
