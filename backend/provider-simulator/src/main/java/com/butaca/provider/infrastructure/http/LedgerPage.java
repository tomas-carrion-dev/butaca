package com.butaca.provider.infrastructure.http;

import com.butaca.provider.application.Ledger.Entry;
import com.butaca.provider.domain.Movement;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** @param nextCursor missing on the last page */
record LedgerPage(List<LedgerEntry> items, @Nullable Long nextCursor) {

    record LedgerEntry(UUID operationId, UUID authorizationId, Movement type, long amountMinorUnits, String currency) {

        static LedgerEntry of(Entry entry) {
            return new LedgerEntry(
                    entry.operationId(),
                    entry.authorizationId(),
                    entry.type(),
                    entry.amountMinorUnits(),
                    entry.currency());
        }
    }

    /** @param found one more than the limit if there is another page */
    static LedgerPage of(List<Entry> found, int limit) {
        var page = found.stream().limit(limit).toList();
        return new LedgerPage(
                page.stream().map(LedgerEntry::of).toList(),
                found.size() > limit ? page.getLast().id() : null);
    }
}
