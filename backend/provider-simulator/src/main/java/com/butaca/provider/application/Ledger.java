package com.butaca.provider.application;

import com.butaca.provider.domain.Movement;
import com.butaca.provider.domain.Operation;
import java.util.List;
import java.util.UUID;

/** The money that moved. Entries are only added. */
public interface Ledger {

    /** Writes the movement of an approved operation, for the whole amount of its authorization. */
    void add(Operation operation);

    /** The entries of a reference that come after the given one, oldest first. */
    List<Entry> find(String reference, long afterId, int limit);

    record Entry(
            long id, UUID operationId, UUID authorizationId, Movement type, long amountMinorUnits, String currency) {}
}
