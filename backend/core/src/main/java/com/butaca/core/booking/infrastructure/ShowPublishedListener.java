package com.butaca.core.booking.infrastructure;

import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.core.booking.application.CreateInventory;
import com.butaca.core.booking.application.Inventory.NewGeneralAdmissionSection;
import com.butaca.core.booking.application.Inventory.NewNumberedSection;
import com.butaca.core.booking.application.Inventory.NewSection;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.core.booking.domain.Seat;
import java.util.stream.Stream;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The id of the show and the version of its policy identify the effect, so the id of the message is
 * not saved.
 */
@Component
class ShowPublishedListener {

    private final CreateInventory createInventory;

    ShowPublishedListener(CreateInventory createInventory) {
        this.createInventory = createInventory;
    }

    @ApplicationModuleListener
    void on(ShowPublished message) {
        var numbered = message.numberedSections().stream()
                .map(section -> new NewNumberedSection(
                        section.sectionId(),
                        section.name(),
                        section.price(),
                        section.seats().stream()
                                .map(seat -> new Seat(seat.seatId(), seat.row(), seat.number()))
                                .toList()));
        var generalAdmission = message.generalAdmissionSections().stream()
                .map(section -> new NewGeneralAdmissionSection(
                        section.sectionId(), section.name(), section.price(), section.capacity()));
        var policy = message.salesPolicy();
        createInventory.create(new ShowInventory(
                message.showId(),
                message.title(),
                message.venue(),
                message.startsAt(),
                new SalesPolicy(policy.version(), policy.salesOpenAt(), policy.maxTicketsPerBuyer()),
                Stream.<NewSection>concat(numbered, generalAdmission).toList()));
    }
}
