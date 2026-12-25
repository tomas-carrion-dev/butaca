package com.butaca.core.catalog.application;

import com.butaca.shared.ShowId;

/** Port: tells the rest of the system what changed in the published shows. */
public interface ShowMessages {

    void published(Show show);

    void policyChanged(ShowId show, SalesPolicy policy);
}
