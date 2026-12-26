package com.butaca.core.booking.application;

import com.butaca.core.booking.application.Inventory.AvailablePlaces;
import com.butaca.shared.ShowId;
import java.util.List;
import org.springframework.stereotype.Service;

/** Says how many places each section of a show has left, and which seats are taken. */
@Service
public class FindAvailability {

    private final Inventory inventory;

    FindAvailability(Inventory inventory) {
        this.inventory = inventory;
    }

    /** Empty if the show is unknown, because a show always has sections. */
    public List<AvailablePlaces> find(ShowId show) {
        return inventory.availability(show);
    }
}
