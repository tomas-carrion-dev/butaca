package com.butaca.core.payments.infrastructure;

import com.butaca.core.payments.application.DueAttempt;
import com.butaca.core.payments.application.DueAttempt.Lookup;
import com.butaca.core.payments.application.DueAttempt.Repetition;
import com.butaca.core.payments.application.Payment;
import com.butaca.core.payments.application.PaymentOrder;
import com.butaca.core.payments.application.Payments;
import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.core.payments.application.ProviderRequest.FollowUp;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.Outcome;
import com.butaca.core.payments.domain.PaymentStatus;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPayments implements Payments {

    private final JdbcClient jdbc;
    private final PaymentsProperties properties;

    JdbcPayments(JdbcClient jdbc, PaymentsProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @Override
    public Optional<Payment> createToAuthorize(PaymentOrder order, Money amount) {
        return create(order, amount, PaymentStatus.AUTHORIZING);
    }

    @Override
    public Optional<Payment> createVoided(PaymentOrder order) {
        return create(order, null, PaymentStatus.VOIDED);
    }

    private Optional<Payment> create(PaymentOrder order, @Nullable Money amount, PaymentStatus status) {
        return jdbc.sql("""
                        INSERT INTO payments.payment (order_id, show_id, amount_minor_units, currency, status,
                                                      correlation_id)
                        VALUES (:order, :show, :amount, :currency, :status, :correlation)
                        ON CONFLICT ON CONSTRAINT payment_order DO NOTHING
                        RETURNING id, order_id, correlation_id, status, authorization_id
                        """)
                .param("order", order.id().value())
                .param("show", order.show().value())
                .param("amount", amount == null ? null : amount.minorUnits())
                .param("currency", amount == null ? null : amount.currency().getCurrencyCode())
                .param("status", status.name())
                .param("correlation", order.correlationId())
                .query(JdbcPayments::payment)
                .optional();
    }

    @Override
    public Optional<Payment> lock(OrderId order) {
        return jdbc.sql("""
                        SELECT id, order_id, correlation_id, status, authorization_id
                        FROM payments.payment
                        WHERE order_id = :order
                        FOR UPDATE
                        """)
                .param("order", order.value())
                .query(JdbcPayments::payment)
                .optional();
    }

    @Override
    public Payment lockByAttempt(UUID key) {
        return jdbc.sql("""
                        SELECT id, order_id, correlation_id, status, authorization_id
                        FROM payments.payment
                        WHERE id = (SELECT payment_id FROM payments.attempt WHERE id = :key)
                        FOR UPDATE
                        """).param("key", key).query(JdbcPayments::payment).single();
    }

    @Override
    public void save(Payment payment) {
        jdbc.sql("UPDATE payments.payment SET status = :status, authorization_id = :authorization WHERE id = :id")
                .param("status", payment.status().name())
                .param("authorization", payment.authorizationId())
                .param("id", payment.id())
                .update();
    }

    @Override
    public boolean hasAttempt(Payment payment, Operation operation) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT FROM payments.attempt
                                       WHERE payment_id = :payment AND operation = :operation)
                        """)
                .param("payment", payment.id())
                .param("operation", operation.name())
                .query(Boolean.class)
                .single();
    }

    /** The first check comes when the call must have ended, also if this process stops now. */
    @Override
    public UUID startAttempt(Payment payment, Operation operation) {
        return jdbc.sql("""
                        INSERT INTO payments.attempt (payment_id, operation, status, next_check_at)
                        VALUES (:payment, :operation, 'REQUESTED',
                                now() + :longestCall * INTERVAL '1 millisecond')
                        RETURNING id
                        """)
                .param("payment", payment.id())
                .param("operation", operation.name())
                .param("longestCall", properties.longestCall().toMillis())
                .query(UUID.class)
                .single();
    }

    @Override
    public boolean resolve(UUID key, Outcome outcome) {
        return jdbc.sql("""
                                UPDATE payments.attempt
                                SET status = :outcome
                                WHERE id = :key AND status IN ('REQUESTED', 'UNKNOWN')
                                """).param("outcome", outcome.name()).param("key", key).update() == 1;
    }

    @Override
    public void markUnknown(UUID key) {
        jdbc.sql("UPDATE payments.attempt SET status = 'UNKNOWN' WHERE id = :key AND status = 'REQUESTED'")
                .param("key", key)
                .update();
    }

    @Override
    public boolean endedAs(UUID key, Outcome outcome) {
        return jdbc.sql("SELECT status = :outcome FROM payments.attempt WHERE id = :key")
                .param("outcome", outcome.name())
                .param("key", key)
                .query(Boolean.class)
                .single();
    }

    @Override
    public boolean raiseAlert(UUID key, Duration age) {
        return jdbc.sql("""
                                UPDATE payments.attempt
                                SET alerted_at = now()
                                WHERE id = :key AND alerted_at IS NULL AND status IN ('REQUESTED', 'UNKNOWN')
                                  AND requested_at <= now() - :age * INTERVAL '1 millisecond'
                                """).param("key", key).param("age", age.toMillis()).update() == 1;
    }

    /**
     * The pause until the next check is about the age of the attempt, up to a limit, and partly random.
     * It is never shorter than a call, so nobody takes the attempt again during this one. MATERIALIZED:
     * the selection runs once, so it never takes more than one.
     */
    @Override
    public Optional<DueAttempt> takeDueAttempt() {
        return jdbc.sql("""
                        WITH due AS MATERIALIZED (
                          SELECT id
                          FROM payments.attempt
                          WHERE status IN ('REQUESTED', 'UNKNOWN') AND next_check_at <= now()
                          ORDER BY next_check_at
                          LIMIT 1
                          FOR UPDATE SKIP LOCKED
                        )
                        UPDATE payments.attempt a
                        SET next_check_at = now() + greatest(
                              :longestCall * INTERVAL '1 millisecond',
                              least(:longestDelay * INTERVAL '1 millisecond', now() - a.requested_at)
                                * (0.5 + random() / 2))
                        FROM due, payments.payment p
                        WHERE a.id = due.id AND p.id = a.payment_id
                        RETURNING a.id, a.operation, p.authorization_id,
                                  a.requested_at + :uncertainty * INTERVAL '1 millisecond' < now() AS arrival_over
                        """)
                .param("longestCall", properties.longestCall().toMillis())
                .param("longestDelay", properties.longestCheckDelay().toMillis())
                .param("uncertainty", properties.longestUncertainty().toMillis())
                .query(JdbcPayments::dueAttempt)
                .optional();
    }

    private static DueAttempt dueAttempt(ResultSet row, int rowNumber) throws SQLException {
        var key = row.getObject("id", UUID.class);
        var operation = Operation.valueOf(row.getString("operation"));
        return operation == Operation.AUTHORIZE
                ? new Lookup(key, row.getBoolean("arrival_over"))
                : new Repetition(new FollowUp(key, operation, row.getObject("authorization_id", UUID.class)));
    }

    private static Payment payment(ResultSet row, int rowNumber) throws SQLException {
        return new Payment(
                row.getObject("id", UUID.class),
                new OrderId(row.getObject("order_id", UUID.class)),
                row.getObject("correlation_id", UUID.class),
                PaymentStatus.valueOf(row.getString("status")),
                row.getObject("authorization_id", UUID.class));
    }
}
