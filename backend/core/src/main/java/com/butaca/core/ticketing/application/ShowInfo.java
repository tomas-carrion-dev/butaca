package com.butaca.core.ticketing.application;

import com.butaca.shared.ShowId;
import java.time.Instant;

/** What a ticket says about its show. */
public record ShowInfo(ShowId id, String title, String venue, Instant startsAt) {}
