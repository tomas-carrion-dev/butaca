package com.butaca.core.booking.domain;

import com.butaca.shared.Money;
import com.butaca.shared.SectionId;

/** What must be known of a section to hold places in it. */
public record SellableSection(SectionId id, boolean numbered, Money price, SalesWindow salesWindow) {}
