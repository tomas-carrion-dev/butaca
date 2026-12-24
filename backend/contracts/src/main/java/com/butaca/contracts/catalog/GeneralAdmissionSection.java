package com.butaca.contracts.catalog;

import static java.util.Objects.requireNonNull;

import com.butaca.shared.Money;
import com.butaca.shared.SectionId;

/** A section without assigned seats, limited only by its capacity. */
public record GeneralAdmissionSection(SectionId sectionId, String name, Money price, int capacity) {

    public GeneralAdmissionSection {
        requireNonNull(sectionId);
        requireNonNull(name);
        requireNonNull(price);
        if (capacity < 1) {
            throw new IllegalArgumentException("A section needs capacity: " + capacity);
        }
    }
}
