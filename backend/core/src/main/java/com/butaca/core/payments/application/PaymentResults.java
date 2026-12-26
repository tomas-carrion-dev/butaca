package com.butaca.core.payments.application;

import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.shared.OrderId;
import java.util.UUID;

/** Port: tells the rest of the system how a command ended. */
public interface PaymentResults {

    void publish(PaymentResult result, OrderId order, UUID correlationId);
}
