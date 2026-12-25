package com.butaca.core.catalog.application;

import com.butaca.shared.Money;
import com.butaca.shared.ShowId;
import java.time.Instant;

/** What the list says about a show. */
public record ShowSummary(
        ShowId id, String title, String venue, Instant startsAt, Instant salesOpenAt, Money lowestPrice) {}
