package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.BuyerAllowances;
import com.butaca.shared.BuyerId;
import com.butaca.shared.ShowId;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcBuyerAllowances implements BuyerAllowances {

    private final JdbcClient jdbc;

    JdbcBuyerAllowances(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * The first condition is for a buyer without a row, and the second for one who has it. When the
     * second is false, PostgreSQL still locks the row, so {@link #find} reads the tickets that caused
     * the rejection. The policy is not locked, because every buyer of the show reads it: if the limit
     * changes just before {@link #find}, the answer already shows the new one.
     */
    @Override
    public boolean take(BuyerId buyer, ShowId show, int quantity) {
        return jdbc.sql("""
                        INSERT INTO booking.buyer_allowance AS a (buyer_id, show_id, tickets)
                        SELECT :buyer, show_id, :quantity
                        FROM booking.sales_policy
                        WHERE show_id = :show AND :quantity <= max_tickets_per_buyer
                        ON CONFLICT ON CONSTRAINT buyer_allowance_pkey DO UPDATE
                        SET tickets = a.tickets + excluded.tickets
                        WHERE a.tickets + excluded.tickets <= (
                          SELECT max_tickets_per_buyer FROM booking.sales_policy WHERE show_id = excluded.show_id
                        )
                        """)
                        .param("buyer", buyer.value())
                        .param("show", show.value())
                        .param("quantity", quantity)
                        .update()
                == 1;
    }

    @Override
    public void giveBack(BuyerId buyer, ShowId show, int quantity) {
        jdbc.sql("""
                        UPDATE booking.buyer_allowance SET tickets = tickets - :quantity
                        WHERE buyer_id = :buyer AND show_id = :show
                        """)
                .param("buyer", buyer.value())
                .param("show", show.value())
                .param("quantity", quantity)
                .update();
    }

    /** Starts from the show, because a policy can arrive before it. */
    @Override
    public Optional<Allowance> find(BuyerId buyer, ShowId show) {
        return jdbc.sql("""
                        SELECT p.max_tickets_per_buyer,
                               greatest(0, p.max_tickets_per_buyer - coalesce(a.tickets, 0)) AS remaining
                        FROM booking.show w
                        JOIN booking.sales_policy p ON p.show_id = w.id
                        LEFT JOIN booking.buyer_allowance a ON a.show_id = w.id AND a.buyer_id = :buyer
                        WHERE w.id = :show
                        """)
                .param("buyer", buyer.value())
                .param("show", show.value())
                .query((row, _) -> new Allowance(row.getInt("max_tickets_per_buyer"), row.getInt("remaining")))
                .optional();
    }
}
