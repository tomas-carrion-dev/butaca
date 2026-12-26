package com.butaca.core.booking.infrastructure;

import java.sql.SQLException;
import org.springframework.dao.DataAccessException;

/** The wait for a row was longer than lock_timeout. Spring has no exception of its own for it. */
final class LockTimeout {

    /** PostgreSQL's {@code lock_not_available}. */
    private static final String LOCK_NOT_AVAILABLE = "55P03";

    private LockTimeout() {}

    static boolean caused(DataAccessException exception) {
        return exception.getMostSpecificCause() instanceof SQLException cause
                && LOCK_NOT_AVAILABLE.equals(cause.getSQLState());
    }
}
