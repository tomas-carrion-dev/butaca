package com.butaca.core.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.butaca.core.booking.application.Orders.ReceivedMessage;
import com.butaca.core.booking.application.UnfinishedOrders.OverdueOrder;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ApplyOrderDeadlinesTest {

    private static final int BATCH = 2;

    /** With only the oldest batch, two orders that always fail would leave the rest waiting for ever. */
    @Test
    void ordersThatFailDoNotStopTheRest() {
        var overdue = IntStream.range(0, 5)
                .mapToObj(second -> new OverdueOrder(
                        new OrderId(UUID.randomUUID()), Instant.EPOCH.plusSeconds(second), UUID.randomUUID()))
                .toList();
        UnfinishedOrders orders = mock();
        when(orders.findOverdue(any(), anyInt())).thenAnswer(call -> {
            int first = overdue.indexOf(call.<OverdueOrder>getArgument(0)) + 1;
            return overdue.subList(first, Math.min(first + BATCH, overdue.size()));
        });
        ApplyOrderMessage applyOrderMessage = mock();
        List<OrderId> told = new ArrayList<>();
        doAnswer(call -> {
                    told.add(call.<ReceivedMessage>getArgument(0).order());
                    if (told.size() <= BATCH) {
                        throw new IllegalStateException("Fails on purpose");
                    }
                    return null;
                })
                .when(applyOrderMessage)
                .apply(any());
        var second = Duration.ofSeconds(1);
        var properties = new BookingProperties(second, second, 1, second, second, second, second, BATCH);

        new ApplyOrderDeadlines(orders, applyOrderMessage, properties).apply();

        assertThat(told)
                .containsExactlyElementsOf(
                        overdue.stream().map(OverdueOrder::id).toList());
    }
}
