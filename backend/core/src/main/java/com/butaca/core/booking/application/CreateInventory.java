package com.butaca.core.booking.application;

import com.butaca.core.booking.application.Inventory.ShowInventory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Prepares the places of a show to be sold. A show is published once, so repeating it does nothing. */
@Service
public class CreateInventory {

    private final Inventory inventory;

    CreateInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Transactional
    public void create(ShowInventory show) {
        inventory.create(show);
    }
}
