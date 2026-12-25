package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.PostgresTestConfiguration;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = "butaca.booking.sweep-interval=100ms")
@Import({PostgresTestConfiguration.class, BookingScenario.class})
class ExpiryJobTest {

    @Test
    void returnsThePlacesOnItsOwn(@Autowired BookingScenario scenario) {
        var show = scenario.create(aShow().generalAdmission(10));
        var section = show.sections().getFirst().id();

        // Twice, because the job also runs when the application starts
        for (int quantity = 1; quantity <= 2; quantity++) {
            scenario.endTimeOf(scenario.hold(request(show, quantity)));

            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(scenario.held(section)).isZero());
        }
    }
}
