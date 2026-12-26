package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.core.booking.domain.Seat;
import com.butaca.core.booking.domain.SellableSection;
import com.butaca.shared.Money;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Port: the places of each section. */
public interface Inventory {

    /** Does nothing if the show already has its inventory. */
    void create(ShowInventory show);

    /** Empty also when the section belongs to another show. */
    Optional<SectionReading> find(ShowId show, SectionId section);

    /** Only for general admission. False, without any change, if the section has fewer places left. */
    boolean hold(SectionId section, int quantity);

    /** Only for a numbered section. All the seats or none. */
    SeatSelection holdSeats(HoldId hold, SectionId section, Set<SeatId> seats);

    /** Only for general admission. */
    void giveBack(SectionId section, int quantity);

    /** Only for general admission. The places go from held to sold. */
    void sell(SectionId section, int quantity);

    /** Only for general admission. */
    void giveBackSold(SectionId section, int quantity);

    /** Frees the seats of all these holds, also the sold ones. */
    void giveBackSeats(List<HoldId> holds);

    /** Empty if the show is unknown. */
    List<AvailablePlaces> availability(ShowId show);

    record ShowInventory(
            ShowId id,
            String title,
            String venue,
            Instant startsAt,
            SalesPolicy salesPolicy,
            List<NewSection> sections) {

        public ShowInventory {
            sections = List.copyOf(sections);
        }
    }

    sealed interface NewSection {

        SectionId id();

        String name();

        Money price();

        int capacity();
    }

    record NewNumberedSection(SectionId id, String name, Money price, List<Seat> seats) implements NewSection {

        public NewNumberedSection {
            seats = List.copyOf(seats);
        }

        @Override
        public int capacity() {
            return seats.size();
        }
    }

    record NewGeneralAdmissionSection(SectionId id, String name, Money price, int capacity) implements NewSection {}

    sealed interface SeatSelection {

        record Held(List<Seat> seats) implements SeatSelection {}

        /** At least one seat does not exist or belongs to another section. */
        record NotInSection() implements SeatSelection {}

        /** @param seats the requested ones that someone else has */
        record Taken(List<SeatId> seats) implements SeatSelection {}
    }

    /** @param readAt the time of the database */
    record SectionReading(SellableSection section, Instant readAt) {}

    /** @param takenSeats empty in general admission */
    record AvailablePlaces(SectionId section, int available, List<SeatId> takenSeats) {}
}
