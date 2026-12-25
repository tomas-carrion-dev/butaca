package com.butaca.provider.infrastructure;

import com.butaca.provider.application.OperationRequest.Authorize;
import com.butaca.provider.application.OperationRequest.FollowUp;
import com.butaca.provider.application.Operations;
import com.butaca.provider.domain.DeclineReason;
import com.butaca.provider.domain.Movement;
import com.butaca.provider.domain.Operation;
import com.butaca.provider.domain.OperationType;
import com.butaca.provider.domain.Payment;
import com.butaca.provider.domain.PaymentToken;
import com.butaca.provider.domain.Purchase;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcOperations implements Operations {

    private final JdbcClient jdbc;

    JdbcOperations(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ProcessedOperation> find(UUID key) {
        return jdbc.sql("""
                        SELECT o.id, o.type, o.authorization_id, o.reason,
                               a.reference, a.amount_minor_units, a.currency, a.payment_token
                        FROM operation o
                        JOIN payment_authorization a ON a.id = o.authorization_id
                        WHERE o.idempotency_key = :key
                        """)
                .param("key", key)
                .query((row, rowNumber) -> new ProcessedOperation(operation(row, rowNumber), purchase(row, rowNumber)))
                .optional();
    }

    @Override
    public Optional<PaymentToken> findToken(UUID authorizationId) {
        return jdbc.sql("SELECT payment_token FROM payment_authorization WHERE id = :id")
                .param("id", authorizationId)
                .query(String.class)
                .optional()
                .map(PaymentToken::new);
    }

    @Override
    public Optional<Payment> lockPayment(UUID authorizationId) {
        return jdbc.sql("""
                        SELECT reference, amount_minor_units, currency, payment_token
                        FROM payment_authorization
                        WHERE id = :id
                        FOR UPDATE
                        """)
                .param("id", authorizationId)
                .query(JdbcOperations::purchase)
                .optional()
                .map(purchase -> new Payment(purchase, movementsOf(authorizationId)));
    }

    /** After the lock, in another statement: one that waits still sees the ledger from before its wait. */
    private Set<Movement> movementsOf(UUID authorizationId) {
        return jdbc.sql("SELECT type FROM ledger_entry WHERE authorization_id = :id")
                .param("id", authorizationId)
                .query((row, _) -> Movement.valueOf(row.getString("type")))
                .set();
    }

    /**
     * One statement, so a repeated key leaves no authorization behind. With the same key in another
     * open transaction, PostgreSQL waits here until that one ends.
     */
    @Override
    public Optional<Operation> add(Authorize request, @Nullable DeclineReason reason) {
        var purchase = request.purchase();
        return jdbc.sql("""
                        WITH added AS (
                          INSERT INTO operation (idempotency_key, type, authorization_id, status, reason)
                          VALUES (:key, :type, uuidv7(), :status, :reason)
                          ON CONFLICT DO NOTHING
                          RETURNING id, type, authorization_id, reason
                        ), added_authorization AS (
                          INSERT INTO payment_authorization
                            (id, reference, amount_minor_units, currency, payment_token)
                          SELECT authorization_id, :reference, :amount, :currency, :token
                          FROM added
                        )
                        SELECT id, type, authorization_id, reason FROM added
                        """)
                .param("key", request.key())
                .param("type", request.type().name())
                .param("status", status(reason))
                .param("reason", nameOf(reason))
                .param("reference", purchase.reference())
                .param("amount", purchase.amountMinorUnits())
                .param("currency", purchase.currency())
                .param("token", purchase.token().value())
                .query(JdbcOperations::operation)
                .optional();
    }

    @Override
    public Optional<Operation> add(FollowUp request, @Nullable DeclineReason reason) {
        return jdbc.sql("""
                        INSERT INTO operation (idempotency_key, type, authorization_id, status, reason)
                        VALUES (:key, :type, :authorization, :status, :reason)
                        ON CONFLICT DO NOTHING
                        RETURNING id, type, authorization_id, reason
                        """)
                .param("key", request.key())
                .param("type", request.type().name())
                .param("authorization", request.authorizationId())
                .param("status", status(reason))
                .param("reason", nameOf(reason))
                .query(JdbcOperations::operation)
                .optional();
    }

    @Override
    public boolean rememberUnanswered(UUID key) {
        return jdbc.sql("""
                        INSERT INTO unanswered_key (idempotency_key)
                        SELECT :key
                        WHERE NOT EXISTS (SELECT 1 FROM operation WHERE idempotency_key = :key)
                        ON CONFLICT DO NOTHING
                        """).param("key", key).update() == 1;
    }

    private static String status(@Nullable DeclineReason reason) {
        return reason == null ? "APPROVED" : "DECLINED";
    }

    private static @Nullable String nameOf(@Nullable DeclineReason reason) {
        return reason == null ? null : reason.name();
    }

    private static Operation operation(ResultSet row, int rowNumber) throws SQLException {
        String reason = row.getString("reason");
        return new Operation(
                row.getObject("id", UUID.class),
                OperationType.valueOf(row.getString("type")),
                row.getObject("authorization_id", UUID.class),
                reason == null ? null : DeclineReason.valueOf(reason));
    }

    private static Purchase purchase(ResultSet row, int rowNumber) throws SQLException {
        return new Purchase(
                row.getString("reference"),
                row.getLong("amount_minor_units"),
                row.getString("currency"),
                new PaymentToken(row.getString("payment_token")));
    }
}
