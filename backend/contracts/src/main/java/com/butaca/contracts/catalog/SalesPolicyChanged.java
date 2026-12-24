package com.butaca.contracts.catalog;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.ShowId;

/** The organizer changed the selling rules of a published show. */
public record SalesPolicyChanged(MessageHeaders headers, ShowId showId, SalesPolicy salesPolicy) {

    public SalesPolicyChanged {
        requireNonNull(headers);
        requireNonNull(showId);
        requireNonNull(salesPolicy);
    }
}
