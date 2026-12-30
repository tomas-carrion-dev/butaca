package com.butaca.core.programs;

import static com.butaca.core.booking.ShowBuilder.aShow;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.CATALOG;
import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static com.butaca.core.programs.ButacaModule.TICKETING;
import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.butaca.core.KafkaTestConfiguration;
import com.butaca.core.PostgresTestConfiguration;
import com.butaca.core.booking.BookingScenario;
import com.butaca.core.booking.MessageFaults;
import com.butaca.core.booking.WholePurchase;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.invariants.CheckedShow;
import com.butaca.core.invariants.Invariants;
import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.programs.MessagesOnTheirWay.ConsumerGroup;
import com.butaca.core.programs.MessagesOnTheirWay.Progress;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Butaca as two programs, each with its own database: one has Catalog and Booking, and the other one Payments
 * and Ticketing. Both are {@code core}, because no service has left it yet, so each one has the group of Booking
 * and its own Kafka. They cannot sell anything together: the messages of one never reach the Kafka of the other.
 */
class SeveralProgramsTest {

    private static final PostgreSQLContainer POSTGRES = PostgresTestConfiguration.newPostgres();
    private static final KafkaContainer FIRST_KAFKA = KafkaTestConfiguration.newKafka();
    private static final KafkaContainer SECOND_KAFKA = KafkaTestConfiguration.newKafka();

    private static ProviderSimulator simulator;
    private static Butaca butaca;

    @BeforeAll
    static void start() throws Exception {
        Startables.deepStart(POSTGRES, FIRST_KAFKA, SECOND_KAFKA).join();
        simulator = new ProviderSimulator(POSTGRES);
        var first = Database.create(POSTGRES, "butaca_first", FIRST_KAFKA);
        var second = Database.create(POSTGRES, "butaca_second", SECOND_KAFKA);
        butaca = Butaca.startSeveral(
                Map.of(CATALOG, first, BOOKING, first, PAYMENTS, second, TICKETING, second),
                simulator,
                WholePurchase.TEST_BEANS);
    }

    @AfterAll
    static void stop() {
        if (butaca != null) {
            butaca.close();
        }
        if (simulator != null) {
            simulator.close();
        }
        SECOND_KAFKA.stop();
        FIRST_KAFKA.stop();
        POSTGRES.stop();
    }

    /** No test leaves its faults or its messages to the next one. */
    @AfterEach
    void finish() {
        butaca.programs()
                .forEach(program ->
                        program.application().getBean(MessageFaults.class).clear());
        await().atMost(Duration.ofSeconds(20))
                .until(() -> butaca.messagesOnTheirWay().all().isEmpty());
    }

    @Test
    void oneStopsAndStartsAgainWhileTheOtherGoesOn() {
        var issued = issueTickets();
        var stopped = butaca.programOf(TICKETING);
        ApplicationContext before = stopped.application();

        stopped.stop();
        try {
            assertThat(butaca.programs()).hasSize(2);
            assertThatThrownBy(() -> before.getBean(TicketingScenario.class)).isInstanceOf(IllegalStateException.class);
            var show = newShow();
            assertThat(shows(BOOKING, show)).isOne();
            assertThat(shows(TICKETING, show))
                    .as("In the database of the other program")
                    .isZero();
        } finally {
            stopped.startAgain();
        }

        assertThat(stopped.application()).isNotSameAs(before);
        assertThat(butaca.bean(TICKETING, TicketingScenario.class).ticketsOf(issued))
                .hasSize(1);
    }

    /** The order of the ticket should be in the other database. */
    @Test
    void aWrongRowOfOneProgramIsFoundWithTheDataOfTheOther() {
        var show = newShow();
        var invariants = new Invariants(butaca.databases());
        invariants.assertHoldOnceSettled(CheckedShow.of(show));

        var orphan = butaca.bean(TICKETING, TicketingScenario.class)
                .issue(anOrder().show(show.id()).withoutSeats(1));

        assertThatThrownBy(() -> invariants.assertHold(CheckedShow.of(show)))
                .hasMessageContaining("always-3-tickets-have-an-order found 1 wrong rows")
                .hasMessageContaining(orphan.id().value().toString());
    }

    @Test
    void theMessagesOfEveryProgramCount() {
        for (var module : List.of(BOOKING, TICKETING)) {
            var held = butaca.bean(module, MessageFaults.class).holdEverything();
            try {
                var order = issueTickets(module);
                await().atMost(Duration.ofSeconds(20)).until(() -> held.size() == 1);

                assertThat(butaca.messagesOnTheirWay().of(order)).hasSize(1);
                assertThat(butaca.messagesOnTheirWay().all()).isNotEmpty();
            } finally {
                held.release();
            }
            await().atMost(Duration.ofSeconds(20))
                    .until(() -> butaca.messagesOnTheirWay().all().isEmpty());
        }
    }

    /** The groups of this test only say numbers. The real ones are in CatalogThroughKafkaTest. */
    @Test
    void whatAConsumerGroupHasNotHandledCountsToo() {
        assertThat(withGroup(new Progress("payments", 5, 5), new Progress("payments", 5, 5)))
                .isEmpty();
        assertThat(withGroup(new Progress("payments", 5, 4), new Progress("payments", 5, 5)))
                .isNotEmpty();
        assertThat(withGroup(new Progress("payments", 5, 5), new Progress("payments", 6, 5)))
                .isNotEmpty();
        assertThat(withGroup(new Progress("payments", 5, 5), new Progress("payments", 6, 6)))
                .as("It received and handled one between the two readings")
                .isNotEmpty();
    }

    private static List<String> withGroup(Progress before, Progress after) {
        Queue<Progress> readings = new ArrayDeque<>(List.of(before, after));
        ConsumerGroup group = readings::remove;
        return new MessagesOnTheirWay(butaca.databases(), List.of(group)).of(new OrderId(UUID.randomUUID()));
    }

    private static ShowInventory newShow() {
        return butaca.bean(BOOKING, BookingScenario.class).create(aShow().generalAdmission(10));
    }

    private static OrderId issueTickets() {
        return issueTickets(TICKETING);
    }

    /** In the program of this module. Its Ticketing says it to its Booking with a message. */
    private static OrderId issueTickets(ButacaModule module) {
        return butaca.bean(module, TicketingScenario.class)
                .issue(anOrder().withoutSeats(1))
                .id();
    }

    private static int shows(ButacaModule module, ShowInventory show) {
        return butaca.databases()
                .of(module)
                .sql("SELECT count(*) FROM booking.show WHERE id = ?")
                .param(show.id().value())
                .query(Integer.class)
                .single();
    }
}
