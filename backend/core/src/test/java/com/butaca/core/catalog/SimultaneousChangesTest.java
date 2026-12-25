package com.butaca.core.catalog;

import static com.butaca.core.catalog.CatalogScenario.ORGANIZER;
import static com.butaca.core.catalog.CatalogScenario.json;
import static com.butaca.core.catalog.ShowJson.aShow;
import static com.butaca.core.catalog.ShowJson.inDays;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.booking.Race;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.LongStream;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** An organizer repeats a request, or several people use the same account at once. */
@CatalogTest
class SimultaneousChangesTest {

    private static final Duration LIMIT = Duration.ofSeconds(10);
    private static final int REQUESTS = 6;

    @Autowired
    private CatalogScenario scenario;

    @Autowired
    private PublishedMessages messages;

    @RepeatedTest(10)
    void publishingAtOnceCreatesOneInventory() throws Exception {
        var show = scenario.draft(aShow().numbered("Stalls", 4500, 2, 5).generalAdmission("Floor", 3000, 100));

        var statuses =
                Race.run(REQUESTS, () -> scenario.publish(show, ORGANIZER).getStatus());

        assertThat(statuses).hasSize(REQUESTS).containsOnly(204);
        assertOneInventory(show);
    }

    @Test
    void publishingAgainCreatesNothing() throws Exception {
        var show = scenario.draft(aShow().numbered("Stalls", 4500, 2, 5).generalAdmission("Floor", 3000, 100));

        assertThat(scenario.publish(show, ORGANIZER).getStatus()).isEqualTo(204);
        assertThat(scenario.publish(show, ORGANIZER).getStatus()).isEqualTo(204);

        assertOneInventory(show);
    }

    private void assertOneInventory(UUID show) throws Exception {
        assertThat(messages.published(show)).hasSize(1);
        await().atMost(LIMIT)
                .untilAsserted(() ->
                        assertThat(scenario.availability(show).getStatus()).isEqualTo(200));
        assertThat(json(scenario.availability(show)).at("/sections").findValuesAsString("available"))
                .containsExactlyInAnyOrder("10", "100");
    }

    @RepeatedTest(10)
    void eachPolicyHasItsOwnVersionAndBookingKeepsTheLast() throws Exception {
        var show = scenario.published(aShow());
        var opening = inDays(1);
        List<Callable<Integer>> changes = new ArrayList<>();
        for (int request = 0; request < REQUESTS; request++) {
            int limit = 10 + request;
            changes.add(
                    () -> scenario.changePolicy(show, ORGANIZER, opening, limit).getStatus());
        }

        assertThat(Race.run(changes)).hasSize(REQUESTS).containsOnly(204);

        assertThat(messages.policyChanges(show))
                .extracting(message -> message.salesPolicy().version())
                .containsExactlyInAnyOrderElementsOf(
                        LongStream.rangeClosed(2, REQUESTS + 1).boxed().toList());
        var last = scenario.policyInCatalog(show);
        assertThat(last.version()).isEqualTo(REQUESTS + 1);
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(scenario.policyInBooking(show)).isEqualTo(last));
    }
}
