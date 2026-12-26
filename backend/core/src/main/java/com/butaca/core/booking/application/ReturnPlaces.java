package com.butaca.core.booking.application;

import static java.util.Comparator.comparing;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.summingInt;

import com.butaca.core.booking.application.SeatHolds.HeldPlaces;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Component;

/**
 * Returns the allowance and the places of holds that ended, in the transaction that ends them.
 *
 * <p>All the allowances go first and then all the sections, each group in the order of its ids. Two
 * transactions that lock the same rows in a different order wait for each other, and PostgreSQL ends
 * one of them with a deadlock error.
 *
 * <p>The seats go last and need no order. Only the transaction that ended their hold returns them, and
 * a buyer who is locking free seats waits for nobody after that.
 */
@Component
class ReturnPlaces {

    private static final Comparator<BuyerAtShow> BY_BUYER_AND_SHOW = comparing(
                    (BuyerAtShow key) -> key.buyer().value())
            .thenComparing(key -> key.show().value());

    private final BuyerAllowances allowances;
    private final Inventory inventory;

    ReturnPlaces(BuyerAllowances allowances, Inventory inventory) {
        this.allowances = allowances;
        this.inventory = inventory;
    }

    private record BuyerAtShow(BuyerId buyer, ShowId show) {}

    void giveBack(List<HeldPlaces> ended) {
        giveBack(ended, inventory::giveBack);
    }

    /** The places of a refunded order, which count as sold and not as held. */
    void giveBackSold(HeldPlaces refunded) {
        giveBack(List.of(refunded), inventory::giveBackSold);
    }

    private void giveBack(List<HeldPlaces> ended, BiConsumer<SectionId, Integer> toSection) {
        var ticketsByBuyer = ended.stream()
                .collect(groupingBy(
                        places -> new BuyerAtShow(places.buyer(), places.show()),
                        () -> new TreeMap<>(BY_BUYER_AND_SHOW),
                        summingInt(HeldPlaces::quantity)));
        var placesBySection = ended.stream()
                .filter(places -> !places.numbered())
                .collect(groupingBy(
                        HeldPlaces::section,
                        () -> new TreeMap<>(comparing(SectionId::value)),
                        summingInt(HeldPlaces::quantity)));
        ticketsByBuyer.forEach((key, tickets) -> allowances.giveBack(key.buyer(), key.show(), tickets));
        placesBySection.forEach(toSection);
        var holdsWithSeats = ended.stream()
                .filter(HeldPlaces::numbered)
                .map(HeldPlaces::hold)
                .toList();
        if (!holdsWithSeats.isEmpty()) {
            inventory.giveBackSeats(holdsWithSeats);
        }
    }
}
