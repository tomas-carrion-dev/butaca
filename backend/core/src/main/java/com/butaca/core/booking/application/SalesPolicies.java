package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.shared.ShowId;

/** Port: the current sales policy of each show. */
public interface SalesPolicies {

    /** Does nothing if the saved version is the same or newer. The show may still be unknown. */
    void save(ShowId show, SalesPolicy policy);
}
