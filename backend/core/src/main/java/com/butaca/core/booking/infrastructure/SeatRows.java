package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.domain.Seat;
import com.butaca.shared.SeatId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/** Reads a row of {@code booking.seat}, for the inventory and for the holds. */
final class SeatRows {

    private SeatRows() {}

    static Seat seat(ResultSet row, int rowNumber) throws SQLException {
        return new Seat(new SeatId(row.getObject("id", UUID.class)), row.getString("row_label"), row.getInt("number"));
    }
}
