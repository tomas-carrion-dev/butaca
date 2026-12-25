package com.butaca.provider.infrastructure;

import com.butaca.provider.application.Ledger;
import com.butaca.provider.domain.Movement;
import com.butaca.provider.domain.Operation;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcLedger implements Ledger {

    private final JdbcClient jdbc;

    JdbcLedger(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(Operation operation) {
        jdbc.sql("""
                        INSERT INTO ledger_entry (operation_id, authorization_id, type, amount_minor_units)
                        SELECT :operation, id, :type, amount_minor_units
                        FROM payment_authorization
                        WHERE id = :authorization
                        """)
                .param("operation", operation.id())
                .param("type", operation.type().movement().name())
                .param("authorization", operation.authorizationId())
                .update();
    }

    @Override
    public List<Entry> find(String reference, long afterId, int limit) {
        return jdbc.sql("""
                        SELECT l.id, l.operation_id, l.authorization_id, l.type, l.amount_minor_units, a.currency
                        FROM ledger_entry l
                        JOIN payment_authorization a ON a.id = l.authorization_id
                        WHERE a.reference = :reference AND l.id > :after
                        ORDER BY l.id
                        LIMIT :limit
                        """)
                .param("reference", reference)
                .param("after", afterId)
                .param("limit", limit)
                .query((row, _) -> new Entry(
                        row.getLong("id"),
                        row.getObject("operation_id", UUID.class),
                        row.getObject("authorization_id", UUID.class),
                        Movement.valueOf(row.getString("type")),
                        row.getLong("amount_minor_units"),
                        row.getString("currency")))
                .list();
    }
}
