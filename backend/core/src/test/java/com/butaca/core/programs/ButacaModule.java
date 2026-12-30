package com.butaca.core.programs;

import java.util.Locale;

/** Who owns each table. A check reads one of them at a time, because each one may have its own database. */
public enum ButacaModule {
    CATALOG,
    BOOKING,
    PAYMENTS,
    TICKETING;

    /** The one that has its tables. */
    public String schema() {
        return name().toLowerCase(Locale.ROOT);
    }
}
