package com.butaca.core.invariants;

import static com.butaca.core.invariants.Invariants.uuids;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.KafkaTestConfiguration;
import com.butaca.core.PostgresTestConfiguration;
import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Many buyers at once against the whole application and the real simulator, with a database of its own. The
 * provider and the listeners fail, the process stops, and meanwhile the invariants are checked. At the end,
 * nothing may be pending and everything must match the ledger of the provider.
 */
final class Market implements AutoCloseable {

    private static final int BUYERS = 16;
    private static final int VISITS = 60;
    private static final int SHOWS = 8;
    private static final int RESTARTS = 2;
    private static final Duration LIMIT = Duration.ofSeconds(90);
    private static final Duration PAUSE_BETWEEN_CHECKS = Duration.ofMillis(50);
    /** Longer than what the simulator takes to process late: what it does then must also be in order. */
    private static final Duration QUIET = Duration.ofMillis(2_500);

    private static final int SHOWN_PROBLEMS = 10;
    private static final int SHOWN_PENDING = 20;

    private final long seed;
    private final PostgreSQLContainer postgres = PostgresTestConfiguration.newPostgres();
    private final KafkaContainer kafka = KafkaTestConfiguration.newKafka();
    private final Queue<String> problems = new ConcurrentLinkedQueue<>();
    private final AtomicInteger visits = new AtomicInteger();
    private final AtomicInteger checks = new AtomicInteger();
    private final CountDownLatch over = new CountDownLatch(1);
    /** How to close what started, also when the rest could not. The last one goes first. */
    private final Deque<Runnable> opened = new ArrayDeque<>(List.<Runnable>of(kafka::stop, postgres::stop));

    private final ProviderSimulator simulator;
    private final RunningButaca butaca;
    private final ModuleDatabases databases;
    private final Invariants invariants;
    private final MarketShows shows;
    private final Door door;

    Market(long seed) throws Exception {
        this.seed = seed;
        try {
            Startables.deepStart(postgres, kafka).join();
            this.simulator = new ProviderSimulator(postgres);
            opened.addFirst(simulator::close);
            this.butaca = new RunningButaca(postgres, kafka, simulator, new Random(seed));
            opened.addFirst(butaca::close);
            this.databases = butaca.databases();
            this.invariants = new Invariants(databases);
            this.shows = new MarketShows(butaca, SHOWS);
            this.door = new Door(butaca, databases);
        } catch (Exception | Error e) {
            close();
            throw e;
        }
    }

    /** Fails if anything is wrong. Returns what happened, to print it. */
    String run() throws Exception {
        List<Integer> halfway = new ArrayList<>();
        List<OrderId> answered = new ArrayList<>();
        try (var threads = Executors.newVirtualThreadPerTaskExecutor()) {
            var helpers = List.of(
                    threads.submit(repeatUntilOver(this::checkWhatAlwaysHolds)),
                    threads.submit(repeatUntilOver(this::bringTheChecksOfPaymentsForward)));
            try {
                var buyers = startBuyers(threads);
                for (int restart = 1; restart <= RESTARTS; restart++) {
                    awaitVisits(BUYERS * VISITS * restart / (RESTARTS + 1), buyers);
                    throwIfAnyFailed(buyers);
                    halfway.add(butaca.restart(BOOKING, this::unfinishedOrders));
                }
                for (var buyer : buyers) {
                    answered.addAll(buyer.get());
                }
                awaitNothingPending();
                door.open();
            } finally {
                over.countDown();
            }
            for (var helper : helpers) {
                helper.get();
            }
        }
        checkTheEnd(answered);
        assertThat(problems.stream().limit(SHOWN_PROBLEMS)).isEmpty();
        assertThat(halfway)
                .as("Unfinished orders when the process stopped")
                .anySatisfy(orders -> assertThat(orders).isPositive());
        butaca.countAll();
        return totals(halfway);
    }

    private List<Future<List<OrderId>>> startBuyers(ExecutorService threads) {
        var seeds = new Random(seed);
        List<Future<List<OrderId>>> buyers = new ArrayList<>();
        for (int buyer = 0; buyer < BUYERS; buyer++) {
            var random = new Random(seeds.nextLong());
            List<Visit> plan = new ArrayList<>();
            for (int visit = 0; visit < VISITS; visit++) {
                // From one show to the next, all the buyers at about the same time
                int show = 1 + Math.min(SHOWS - 1, visit * SHOWS / VISITS + random.nextInt(2));
                plan.add(Visit.next(random, show));
            }
            buyers.add(threads.submit(() -> follow(plan)));
        }
        return buyers;
    }

    private List<OrderId> follow(List<Visit> plan) throws Exception {
        var buyer = new MarketBuyer(butaca, shows, door, databases);
        for (Visit visit : plan) {
            buyer.visit(visit);
            door.open();
            visits.incrementAndGet();
            if (over.await(visit.pauseInMilliseconds(), TimeUnit.MILLISECONDS)) {
                break;
            }
        }
        return buyer.orders();
    }

    /** A buyer who failed is over too, and then nobody would reach the number. */
    private void awaitVisits(int number, List<Future<List<OrderId>>> buyers) {
        await().atMost(LIMIT)
                .until(() -> visits.get() >= number || buyers.stream().anyMatch(Future::isDone));
    }

    /** Before a restart, which would hide the cause. */
    private static void throwIfAnyFailed(List<Future<List<OrderId>>> buyers) throws Exception {
        for (var buyer : buyers) {
            if (buyer.state() == Future.State.FAILED) {
                buyer.get();
            }
        }
    }

    private Callable<Boolean> repeatUntilOver(Runnable task) {
        return () -> {
            while (!over.await(PAUSE_BETWEEN_CHECKS.toMillis(), TimeUnit.MILLISECONDS)) {
                task.run();
            }
            return true;
        };
    }

    private void checkWhatAlwaysHolds() {
        if (problems.isEmpty()) {
            shows.check(shows.all(), invariants::broken)
                    .forEach(violation -> problems.add("While it ran: " + violation));
            checks.incrementAndGet();
        }
    }

    /**
     * As another instance that comes too early, so the checks compete with the calls that go on. Only for half of
     * the attempts, by the last byte of the id, which is random. The other half waits until its call ends.
     * Otherwise, a retry charges before the call without an answer ends, and nobody sees an order that is
     * completed without a charge.
     */
    private void bringTheChecksOfPaymentsForward() {
        databases.of(PAYMENTS).sql("""
                        UPDATE payments.attempt SET next_check_at = now()
                        WHERE id IN (SELECT id FROM payments.attempt
                                     WHERE status IN ('REQUESTED', 'UNKNOWN') AND next_check_at > now()
                                       AND random() < 0.3
                                       AND (status = 'UNKNOWN' OR get_byte(uuid_send(id), 15) % 2 = 0)
                                     FOR UPDATE SKIP LOCKED)
                        """).update();
    }

    private int unfinishedOrders() {
        return databases.of(BOOKING).sql("""
                        SELECT count(*) FROM booking.order_process
                        WHERE status NOT IN ('COMPLETED', 'CANCELLED', 'REFUNDED')
                        """).query(Integer.class).single();
    }

    private void awaitNothingPending() {
        await().atMost(LIMIT)
                .during(QUIET)
                .untilAsserted(() -> assertThat(pending()).as("Still pending").isEmpty());
    }

    /** An order of the show of the disputes may wait for ever once a person was told. */
    private List<String> pending() {
        var disputes = shows.get(MarketShows.DISPUTES).id().value();
        var waitForAPerson = databases
                .of(PAYMENTS)
                .sql("""
                        SELECT p.order_id FROM payments.payment p JOIN payments.attempt a ON a.payment_id = p.id
                        WHERE p.show_id = ? AND a.alerted_at IS NOT NULL
                        """)
                .param(disputes)
                .query(UUID.class)
                .list();
        var ofBooking = databases
                .of(BOOKING)
                .sql("""
                        SELECT concat_ws(' ', 'order', id, status, failure_reason) FROM booking.order_process
                        WHERE status NOT IN ('COMPLETED', 'CANCELLED', 'REFUNDED') AND id <> ALL(:waiting)
                        UNION ALL
                        SELECT concat_ws(' ', 'overdue hold', id) FROM booking.seat_hold
                        WHERE status = 'ACTIVE' AND expires_at <= now()
                        """)
                .param("waiting", uuids(waitForAPerson.stream()))
                .query(String.class)
                .list();
        var ofPayments = databases
                .of(PAYMENTS)
                .sql("""
                        SELECT concat_ws(' ', 'attempt', a.operation, a.status, 'of order', p.order_id)
                        FROM payments.attempt a JOIN payments.payment p ON p.id = a.payment_id
                        WHERE a.status IN ('REQUESTED', 'UNKNOWN')
                          AND NOT (p.show_id = :disputes AND a.alerted_at IS NOT NULL)
                        """)
                .param("disputes", disputes)
                .query(String.class)
                .list();
        return Stream.of(butaca.messagesOnTheirWay(), ofBooking, ofPayments)
                .flatMap(List::stream)
                .limit(SHOWN_PENDING)
                .toList();
    }

    private void checkTheEnd(List<OrderId> answered) {
        var disputes = List.of(shows.get(MarketShows.DISPUTES).id());
        var ledger = new LedgerCheck(databases, simulator);
        shows.check(shows.onSale(), invariants::brokenOnceSettled)
                .forEach(violation -> problems.add("At the end: " + violation));
        shows.check(disputes, invariants::broken)
                .forEach(violation -> problems.add("At the end, in the disputes: " + violation));
        problems.addAll(ledger.wrongOrders(shows.onSale()));
        problems.addAll(ledger.wrongChargesOfOrders(disputes));
        problems.addAll(ledger.purchasesWithoutAnOrder());
        problems.addAll(door.wrongEntries(shows.all()));
        var saved = databases
                .of(BOOKING)
                .sql("SELECT count(*) FROM booking.order_process WHERE id = ANY(:ids)")
                .param("ids", uuids(answered.stream().map(OrderId::value)))
                .query(Integer.class)
                .single();
        if (saved != answered.size()) {
            problems.add(answered.size() + " orders were answered to their buyers, and only " + saved + " exist");
        }
    }

    private String totals(List<Integer> halfway) {
        Map<String, Integer> ends = new TreeMap<>();
        databases
                .of(BOOKING)
                .sql("""
                        SELECT concat_ws(' ', status, failure_reason) AS status, count(*) AS orders
                        FROM booking.order_process GROUP BY 1
                        """)
                .query((row, _) -> ends.put(row.getString("status"), row.getInt("orders")))
                .list();
        return "orders=" + ends.values().stream().mapToInt(Integer::intValue).sum() + " " + ends + ", ledger="
                + new LedgerCheck(databases, simulator).totals(shows.all()) + ", entries=" + door.entries()
                + ", restarts=" + halfway.size() + " with unfinished orders " + halfway + ", repeated messages="
                + butaca.repetitions() + ", failed listeners=" + butaca.failures() + ", checks=" + checks;
    }

    @Override
    public void close() {
        over.countDown();
        opened.forEach(Runnable::run);
    }
}
