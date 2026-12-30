package com.butaca.core.booking;

import static com.butaca.core.catalog.ShowJson.aShow;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.CATALOG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.core.KafkaTest;
import com.butaca.core.PostgresTestConfiguration;
import com.butaca.core.booking.MessageFaults.Hold;
import com.butaca.core.booking.MessageFaults.Moment;
import com.butaca.core.catalog.CatalogScenario;
import com.butaca.core.programs.MessagesOnTheirWay;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.testcontainers.kafka.KafkaContainer;

/** From the request that publishes a show until it is on sale, while Kafka or Booking fail. */
@SpringBootTest(
        properties = {
            "butaca.events.resubmission-interval=200ms",
            "butaca.events.shortest-wait=200ms",
            "butaca.messaging.connection-timeout=1s",
            "butaca.messaging.confirmation-timeout=2s"
        })
@AutoConfigureMockMvc
@KafkaTest
@Import({PostgresTestConfiguration.class, CatalogScenario.class, MessageFaults.class})
class CatalogThroughKafkaTest {

    private static final Duration LIMIT = Duration.ofSeconds(30);

    private record SavedPlaces(int sections, int seats) {}

    @Autowired
    private CatalogScenario catalog;

    @Autowired
    private MessageFaults faults;

    @Autowired
    private MessagesOnTheirWay messages;

    @Autowired
    private ModuleDatabases databases;

    @Autowired
    private KafkaContainer kafka;

    @AfterEach
    void forgetFaults() {
        faults.clear();
    }

    @Test
    void aShowPublishedWhileKafkaDoesNotAnswerGoesOnSaleLater() throws Exception {
        UUID show;
        kafka.getDockerClient().pauseContainerCmd(kafka.getContainerId()).exec();
        try {
            show = catalog.published(aShow());
            await().atMost(LIMIT).until(() -> registryOf(show).contains("FAILED"));
            assertThat(isOnSale(show)).isFalse();
        } finally {
            kafka.getDockerClient().unpauseContainerCmd(kafka.getContainerId()).exec();
        }

        await().atMost(LIMIT).until(() -> isOnSale(show));
        awaitDelivery(show);
    }

    @Test
    void aMessageThatWasHandledButNotConfirmedArrivesAgainAndChangesNothing() throws Exception {
        faults.failNext(ShowPublished.class, Moment.AFTER);
        var first = faults.holdNext(ShowPublished.class);
        UUID show;
        Hold second;
        try {
            show = catalog.published(aShow().numbered("Stalls", 9000, 2, 5).generalAdmission("Floor", 3000, 100));
            await().atMost(LIMIT).until(() -> first.size() == 1);
            // Before the first delivery goes on, so the second one cannot pass by
            second = faults.holdNext(ShowPublished.class);
        } finally {
            first.release();
        }
        try {
            await().atMost(LIMIT).until(() -> second.size() == 1);
            assertThat(isOnSale(show)).as("Saved by the first delivery").isTrue();
            assertThat(messages.of(new ShowId(show))).isNotEmpty();
        } finally {
            second.release();
        }

        awaitDelivery(show);
        assertThat(placesOf(show)).isEqualTo(new SavedPlaces(2, 10));
    }

    @Test
    void aMessageThatLeftTheRegistryAndNobodyHandledIsOnItsWay() throws Exception {
        var held = faults.holdNext(ShowPublished.class);
        try {
            var show = catalog.published(aShow());
            await().atMost(LIMIT)
                    .until(() -> held.size() == 1 && registryOf(show).isEmpty());

            assertThat(messages.of(new ShowId(show)))
                    .isNotEmpty()
                    .allSatisfy(pending -> assertThat(pending).contains("not handled yet", "booking"));
            assertThat(messages.all()).isNotEmpty();
        } finally {
            held.release();
        }
        await().atMost(LIMIT).until(() -> messages.all().isEmpty());
    }

    /** With the texts that take more bytes, of the longest length: three for each character. */
    @Test
    void theLargestShowThatTheApiAcceptsGoesOnSale() throws Exception {
        var rows = IntStream.range(0, 50)
                .mapToObj(row -> "座".repeat(9) + (char) ('一' + row))
                .toList();
        var largest =
                aShow().title("座".repeat(200)).venue("座".repeat(200)).numbered("座".repeat(100), 100_000_000, rows, 100);
        for (int section = 0; section < 20; section++) {
            largest.generalAdmission("座".repeat(100), 100_000_000, 100_000);
        }

        var show = catalog.published(largest);

        await().atMost(LIMIT).until(() -> isOnSale(show));
        awaitDelivery(show);
        assertThat(placesOf(show)).isEqualTo(new SavedPlaces(21, 5_000));
    }

    private boolean isOnSale(UUID show) throws Exception {
        return catalog.availability(show).getStatus() == 200;
    }

    /** Also fails if it ends in the dead letters. */
    private void awaitDelivery(UUID show) {
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(messages.of(new ShowId(show))).isEmpty());
    }

    private List<String> registryOf(UUID show) {
        return databases
                .of(CATALOG)
                .sql("SELECT status FROM events.event_publication WHERE strpos(serialized_event, ?) > 0")
                .param(show.toString())
                .query(String.class)
                .list();
    }

    private SavedPlaces placesOf(UUID show) {
        return databases
                .of(BOOKING)
                .sql("""
                        SELECT count(DISTINCT c.id) AS sections, count(s.id) AS seats
                        FROM booking.section c LEFT JOIN booking.seat s ON s.section_id = c.id
                        WHERE c.show_id = ?
                        """)
                .param(show)
                .query(SavedPlaces.class)
                .single();
    }
}
