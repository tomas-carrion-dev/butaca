package com.butaca.core.ticketing.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.butaca.core.ticketing.TicketingTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** What the database never accepts, whatever the application does. */
@TicketingTest
class TicketTableTest {

    @Autowired
    private JdbcClient jdbc;

    private final UUID order = UUID.randomUUID();
    private final UUID show = UUID.randomUUID();
    private final UUID seat = UUID.randomUUID();

    @Test
    void aSeatOfAShowHasOneTicket() {
        insert(order, 1, seat);

        assertThatThrownBy(() -> insert(UUID.randomUUID(), 1, seat))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("ticket_show_seat");
    }

    @Test
    void aPlaceOfAnOrderHasOneTicket() {
        insert(order, 1, seat);

        assertThatThrownBy(() -> insert(order, 1, UUID.randomUUID()))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("ticket_order_position");
    }

    @Test
    void ticketsWithoutASeatDoNotCollide() {
        insert(order, 1, null);
        insert(order, 2, null);

        assertThat(jdbc.sql("SELECT count(*) FROM ticketing.ticket WHERE show_id = ?")
                        .param(show)
                        .query(Integer.class)
                        .single())
                .isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({
        "ticket_position_positive,           position = 0",
        "ticket_seat_complete,               seat_row = NULL",
        "ticket_credential_version_positive, credential_version = 0",
        "ticket_status_known,                status = 'OTHER'",
        "ticket_check_in_only_if_used,       status = 'USED'",
        "ticket_check_in_only_if_used,       checked_in_at = now()",
    })
    void rejectsAnImpossibleTicket(String constraint, String change) {
        insert(order, 1, seat);

        assertThatThrownBy(() -> jdbc.sql("UPDATE ticketing.ticket SET " + change + " WHERE order_id = ?")
                        .param(order)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    private void insert(UUID order, int position, UUID seat) {
        jdbc.sql("""
                        INSERT INTO ticketing.ticket (order_id, position, buyer_id, show_id, show_title, venue,
                                                      show_starts_at, section_name, seat_id, seat_row, seat_number,
                                                      attendee_name, status)
                        VALUES (:order, :position, uuidv7(), :show, 'Example Show', 'Example Hall', now(), 'Stalls',
                                :seat, :row, :number, 'Example Person', 'VALID')
                        """)
                .param("order", order)
                .param("position", position)
                .param("show", show)
                .param("seat", seat)
                .param("row", seat == null ? null : "A")
                .param("number", seat == null ? null : 1)
                .update();
    }
}
