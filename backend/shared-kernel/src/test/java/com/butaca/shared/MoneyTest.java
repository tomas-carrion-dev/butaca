package com.butaca.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Currency;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void addsAmountsOfTheSameCurrency() {
        assertThat(money(4500, "EUR").plus(money(50, "EUR"))).isEqualTo(money(4550, "EUR"));
    }

    @Test
    void rejectsAddingAnotherCurrency() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> money(4500, "EUR").plus(money(50, "USD")))
                .withMessageContaining("USD")
                .withMessageContaining("EUR");
    }

    @Test
    void multipliesByAQuantity() {
        assertThat(money(4500, "EUR").times(3)).isEqualTo(money(13500, "EUR"));
    }

    @Test
    void acceptsZeroButNoNegativeAmount() {
        assertThat(money(0, "EUR").minorUnits()).isZero();
        assertThatIllegalArgumentException().isThrownBy(() -> money(-1, "EUR"));
    }

    @Test
    void rejectsANegativeQuantityOfAnyAmount() {
        assertThat(money(4500, "EUR").times(0)).isEqualTo(money(0, "EUR"));
        assertThatIllegalArgumentException().isThrownBy(() -> money(0, "EUR").times(-1));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> money(Long.MAX_VALUE, "EUR").times(-2));
    }

    @Test
    void rejectsACodeThatIsNotACurrencyToPayWith() {
        assertThatIllegalArgumentException().isThrownBy(() -> money(1, "XXX"));
    }

    @Test
    void failsInsteadOfOverflowing() {
        Money largest = money(Long.MAX_VALUE, "EUR");

        assertThatExceptionOfType(ArithmeticException.class).isThrownBy(() -> largest.plus(money(1, "EUR")));
        assertThatExceptionOfType(ArithmeticException.class).isThrownBy(() -> largest.times(2));
    }

    private static Money money(long minorUnits, String currency) {
        return new Money(minorUnits, Currency.getInstance(currency));
    }
}
