package com.butaca.core.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.invariants.LedgerCheck.Bill;
import com.butaca.core.payments.ProviderSimulator.Movement;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** What the comparison with the ledger accepts and what it does not. */
class LedgerCheckTest {

    private static final Currency EURO = Currency.getInstance("EUR");
    private static final Money PRICE = new Money(9000, EURO);

    @ParameterizedTest
    @CsvSource({
        "COMPLETED, HOLD CHARGE",
        "REFUNDED, HOLD CHARGE REFUND",
        "CANCELLED, HOLD RELEASE",
        "CANCELLED, ''",
    })
    void acceptsEveryEnd(String status, String movements) {
        assertThat(LedgerCheck.wrongCharges(bill(status), ledger(movements))).isEmpty();
        assertThat(LedgerCheck.wrongEnd(bill(status), ledger(movements))).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "COMPLETED, HOLD",
        "COMPLETED, HOLD CHARGE REFUND",
        "REFUNDED, HOLD CHARGE",
        "CANCELLED, HOLD CHARGE",
        "CANCELLED, HOLD",
        "CAPTURING, HOLD CHARGE",
    })
    void findsMoneyInLimbo(String status, String movements) {
        assertThat(LedgerCheck.wrongEnd(bill(status), ledger(movements)))
                .singleElement()
                .asString()
                .startsWith("Invariant 3");
    }

    @Test
    void findsASecondCharge() {
        assertThat(LedgerCheck.wrongCharges(bill("COMPLETED"), ledger("HOLD CHARGE HOLD CHARGE")))
                .singleElement()
                .asString()
                .startsWith("Invariant 2: more than one charge");
    }

    @Test
    void findsAnotherAmount() {
        var bill = bill("COMPLETED");
        var movements = List.of(new Movement("HOLD", PRICE), new Movement("CHARGE", new Money(4500, EURO)));

        assertThat(LedgerCheck.wrongCharges(bill, movements))
                .singleElement()
                .asString()
                .startsWith("Invariant 2: another amount");
    }

    /** A payment that was voided before its authorization arrived has no amount, so nothing can move. */
    @Test
    void findsAMovementWithoutAPrice() {
        var bill = new Bill(new OrderId(UUID.randomUUID()), "VOIDED", Optional.empty());

        assertThat(LedgerCheck.wrongCharges(bill, List.of())).isEmpty();
        assertThat(LedgerCheck.wrongCharges(bill, ledger("HOLD"))).hasSize(1);
    }

    @Test
    void findsAPurchaseWithoutAnOrder() {
        assertThat(LedgerCheck.withoutAnOrder(List.of("known", "orphan"), Set.of("known", "never-sent")))
                .singleElement()
                .asString()
                .startsWith("Invariant 3")
                .endsWith("orphan");
    }

    private static Bill bill(String status) {
        return new Bill(new OrderId(UUID.randomUUID()), status, Optional.of(PRICE));
    }

    private static List<Movement> ledger(String types) {
        return Arrays.stream(types.split(" "))
                .filter(type -> !type.isEmpty())
                .map(type -> new Movement(type, PRICE))
                .toList();
    }
}
