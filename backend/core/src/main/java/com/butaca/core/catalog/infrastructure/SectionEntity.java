package com.butaca.core.catalog.infrastructure;

import com.butaca.core.catalog.application.NewShow.NewGeneralAdmissionSection;
import com.butaca.core.catalog.application.NewShow.NewNumberedSection;
import com.butaca.core.catalog.application.Section;
import com.butaca.core.catalog.application.Section.GeneralAdmissionSection;
import com.butaca.core.catalog.application.Section.NumberedSection;
import com.butaca.core.catalog.application.Section.SeatRow;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.hibernate.annotations.ListIndexBase;

@Entity
@Table(schema = "catalog", name = "section")
class SectionEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "show_id")
    private ShowEntity show;

    private int position;
    private String name;
    private boolean numbered;
    private long priceMinorUnits;
    private int capacity;

    @ElementCollection
    @CollectionTable(schema = "catalog", name = "seat_row", joinColumns = @JoinColumn(name = "section_id"))
    @OrderColumn(name = "position")
    @ListIndexBase(1)
    private List<SeatRowColumns> rows = new ArrayList<>();

    /** For Hibernate, which fills the fields. */
    protected SectionEntity() {}

    /** @param newIds gives the id of the section and of each seat */
    SectionEntity(ShowEntity show, int position, NewNumberedSection section, Supplier<UUID> newIds) {
        this.id = newIds.get();
        this.show = show;
        this.position = position;
        this.name = section.name();
        this.numbered = true;
        this.priceMinorUnits = section.price().minorUnits();
        section.rows().forEach(row -> {
            var seats = Stream.generate(newIds).limit(row.seatCount()).toArray(UUID[]::new);
            rows.add(new SeatRowColumns(row.label(), seats));
            capacity += seats.length;
        });
    }

    SectionEntity(ShowEntity show, int position, NewGeneralAdmissionSection section, Supplier<UUID> newIds) {
        this.id = newIds.get();
        this.show = show;
        this.position = position;
        this.name = section.name();
        this.numbered = false;
        this.priceMinorUnits = section.price().minorUnits();
        this.capacity = section.capacity();
    }

    Section toSection() {
        var sectionId = new SectionId(id);
        var price = show.price(priceMinorUnits);
        if (numbered) {
            return new NumberedSection(
                    sectionId,
                    name,
                    price,
                    rows.stream().map(SeatRowColumns::toRow).toList());
        }
        return new GeneralAdmissionSection(sectionId, name, price, capacity);
    }

    @Embeddable
    record SeatRowColumns(String label, UUID[] seatIds) {

        SeatRow toRow() {
            return new SeatRow(label, Stream.of(seatIds).map(SeatId::new).toList());
        }
    }
}
