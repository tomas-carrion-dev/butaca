package com.butaca.provider.domain;

/** The kinds of entry in the ledger. Only a charge takes money from the buyer. */
public enum Movement {
    HOLD,
    CHARGE,
    RELEASE,
    REFUND
}
