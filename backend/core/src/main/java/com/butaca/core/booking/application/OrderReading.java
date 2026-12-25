package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.OrderState;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.time.Instant;

/** An order as its buyer sees it. */
public record OrderReading(
        OrderId id,
        ShowId show,
        String showTitle,
        Instant showStartsAt,
        String sectionName,
        int quantity,
        Money totalPrice,
        OrderState state,
        Instant createdAt) {}
