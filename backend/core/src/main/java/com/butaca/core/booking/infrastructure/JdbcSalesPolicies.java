package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.SalesPolicies;
import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.shared.ShowId;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSalesPolicies implements SalesPolicies {

    private final JdbcClient jdbc;

    JdbcSalesPolicies(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The version decides, so messages can arrive repeated, at once or in any order. */
    @Override
    public void save(ShowId show, SalesPolicy policy) {
        jdbc.sql("""
                        INSERT INTO booking.sales_policy AS p (show_id, version, sales_open_at, max_tickets_per_buyer)
                        VALUES (:show, :version, :salesOpenAt, :limit)
                        ON CONFLICT ON CONSTRAINT sales_policy_pkey DO UPDATE
                        SET version = excluded.version,
                            sales_open_at = excluded.sales_open_at,
                            max_tickets_per_buyer = excluded.max_tickets_per_buyer
                        WHERE p.version < excluded.version
                        """)
                .param("show", show.value())
                .param("version", policy.version())
                // The driver does not accept an Instant as a parameter
                .param("salesOpenAt", policy.salesOpenAt().atOffset(ZoneOffset.UTC))
                .param("limit", policy.maxTicketsPerBuyer())
                .update();
    }
}
