package com.butaca.contracts.catalog;

import com.butaca.shared.Money;
import com.butaca.shared.SectionId;

/** A section without assigned seats, limited only by its capacity. */
public record GeneralAdmissionSection(SectionId sectionId, String name, Money price, int capacity) {

    public GeneralAdmissionSection {
        if (capacity < 1) {
            throw new IllegalArgumentException("A section needs capacity: " + capacity);
        }
    }
}
