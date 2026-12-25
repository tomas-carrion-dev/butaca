package com.butaca.core.booking.infrastructure;

import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.core.booking.application.CreateInventory;
import com.butaca.core.booking.application.Inventory.NewSection;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.domain.SalesWindow;
import java.util.stream.Stream;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** The id of the show identifies the effect, so the id of the message is not saved. */
@Component
class ShowPublishedListener {

    private final CreateInventory createInventory;

    ShowPublishedListener(CreateInventory createInventory) {
        this.createInventory = createInventory;
    }

    @ApplicationModuleListener
    void on(ShowPublished message) {
        var numbered = message.numberedSections().stream()
                .map(section -> new NewSection(
                        section.sectionId(),
                        true,
                        section.price(),
                        section.seats().size()));
        var generalAdmission = message.generalAdmissionSections().stream()
                .map(section -> new NewSection(section.sectionId(), false, section.price(), section.capacity()));
        createInventory.create(new ShowInventory(
                message.showId(),
                new SalesWindow(message.salesPolicy().salesOpenAt(), message.startsAt()),
                Stream.concat(numbered, generalAdmission).toList()));
    }
}
