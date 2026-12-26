package com.butaca.core.booking.application;

import com.butaca.core.booking.application.Inventory.ShowInventory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Prepares the places of a show to be sold. Repeating it does nothing. */
@Service
public class CreateInventory {

    private final Inventory inventory;
    private final SalesPolicies policies;

    CreateInventory(Inventory inventory, SalesPolicies policies) {
        this.inventory = inventory;
        this.policies = policies;
    }

    @Transactional
    public void create(ShowInventory show) {
        inventory.create(show);
        policies.save(show.id(), show.salesPolicy());
    }
}
