package com.butaca.contracts.catalog;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.ShowId;

/** The organizer changed the selling rules of a published show. */
public record SalesPolicyChanged(MessageHeaders headers, ShowId showId, SalesPolicy salesPolicy) {}
