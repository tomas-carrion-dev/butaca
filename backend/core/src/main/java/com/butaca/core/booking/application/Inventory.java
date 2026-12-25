package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.core.booking.domain.SellableSection;
import com.butaca.shared.Money;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Port: the places of each section. */
public interface Inventory {

    /** Does nothing if the show already has its inventory. */
    void create(ShowInventory show);

    /** Empty also when the section belongs to another show. */
    Optional<SectionReading> find(ShowId show, SectionId section);

    /** False, without any change, if the section has fewer places left. */
    boolean hold(SectionId section, int quantity);

    void giveBack(SectionId section, int quantity);

    /** Empty if the show is unknown. */
    List<AvailablePlaces> availability(ShowId show);

    record ShowInventory(ShowId id, Instant startsAt, SalesPolicy salesPolicy, List<NewSection> sections) {

        public ShowInventory {
            sections = List.copyOf(sections);
        }
    }

    record NewSection(SectionId id, boolean numbered, Money price, int capacity) {}

    /** @param readAt the time of the database */
    record SectionReading(SellableSection section, Instant readAt) {}

    record AvailablePlaces(SectionId section, int available) {}
}
