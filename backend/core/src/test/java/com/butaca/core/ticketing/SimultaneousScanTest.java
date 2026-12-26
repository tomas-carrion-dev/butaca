package com.butaca.core.ticketing;

import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.Race;
import com.butaca.core.ticketing.application.CheckInResult;
import com.butaca.core.ticketing.application.CheckInResult.Accepted;
import com.butaca.core.ticketing.application.CheckInResult.AlreadyUsed;
import com.butaca.core.ticketing.application.CheckInTicket;
import com.butaca.shared.ShowId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Invariant 4: a valid QR code allows one entry. */
@TicketingTest
class SimultaneousScanTest {

    private static final int DEVICES = 16;

    @Autowired
    private TicketingScenario scenario;

    @Autowired
    private CheckInTicket checkInTicket;

    @Autowired
    private JdbcClient jdbc;

    private record Scan(UUID device, CheckInResult result) {}

    private record SavedCheckIn(String status, UUID checkedInDeviceId) {}

    @RepeatedTest(20)
    void oneOfManyScannersLetsThePersonIn() throws Exception {
        var order = scenario.issue(anOrder().withoutSeats(1));
        String code = scenario.codeOf(order);

        var scans = Race.run(IntStream.range(0, DEVICES)
                .mapToObj(_ -> scan(code, order.show().id(), UUID.randomUUID()))
                .toList());

        var accepted =
                scans.stream().filter(scan -> scan.result() instanceof Accepted).toList();
        assertThat(accepted).hasSize(1);
        var winner = accepted.getFirst();
        var entry = ((Accepted) winner.result()).checkedInAt();
        assertThat(scans)
                .filteredOn(scan -> !scan.equals(winner))
                .hasSize(DEVICES - 1)
                .allSatisfy(scan -> assertThat(scan.result()).isEqualTo(new AlreadyUsed(entry, false)));
        assertThat(checkInTicket.checkIn(code, order.show().id(), winner.device()))
                .isEqualTo(new AlreadyUsed(entry, true));
        assertThat(savedCheckIns(order.id().value())).containsExactly(new SavedCheckIn("USED", winner.device()));
        scenario.assertTicketsAddUp(order.show().id());
    }

    private Callable<Scan> scan(String code, ShowId show, UUID device) {
        return () -> new Scan(device, checkInTicket.checkIn(code, show, device));
    }

    private List<SavedCheckIn> savedCheckIns(UUID order) {
        return jdbc.sql("SELECT status, checked_in_device_id FROM ticketing.ticket WHERE order_id = ?")
                .param(order)
                .query(SavedCheckIn.class)
                .list();
    }
}
