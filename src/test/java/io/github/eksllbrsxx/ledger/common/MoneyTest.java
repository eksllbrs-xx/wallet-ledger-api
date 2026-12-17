package io.github.eksllbrsxx.ledger.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @ParameterizedTest
    @CsvSource({"1, 100", "0.5, 50", "0.05, 5", "1250.50, 125050", "1250.5, 125050", "0.01, 1", "1000000000, 100000000000"})
    void parses_amounts_with_up_to_two_decimals(String text, long centavos) {
        assertThat(Money.parse(text).centavos()).isEqualTo(centavos);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"1.005", "-1", "+1", "1e3", "1,000", " 1", "1 ", "01", ".5", "1.", "abc", "１", "0", "0.00",
        "1000000000.01", "99999999999"})
    void rejects_anything_else_instead_of_rounding(String text) {
        assertThatThrownBy(() -> Money.parse(text)).isInstanceOf(Money.InvalidAmountException.class);
    }

    @ParameterizedTest
    @CsvSource({"0, 0.00", "5, 0.05", "125050, 1250.50", "-125005, -1250.05", "100, 1.00", "-9223372036854775808, -92233720368547758.08", "9223372036854775807, 92233720368547758.07"})
    void formats_with_exactly_two_decimals(long centavos, String text) {
        assertThat(Money.ofCentavos(centavos)).hasToString(text);
    }

    @Test
    void arithmetic_is_exact_and_refuses_to_overflow() {
        assertThat(Money.parse("0.10").plus(Money.parse("0.20"))).isEqualTo(Money.parse("0.30"));
        assertThat(Money.parse("5").minus(Money.parse("7.5"))).isEqualTo(Money.ofCentavos(-250));
        assertThat(Money.parse("1").negate().isNegative()).isTrue();
        assertThatThrownBy(() -> Money.ofCentavos(Long.MAX_VALUE).plus(Money.ofCentavos(1))).isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> Money.ofCentavos(Long.MIN_VALUE).negate()).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void compares_by_amount() {
        assertThat(Money.parse("2")).isGreaterThan(Money.parse("1.99"));
        assertThat(Money.parse("2").isGreaterThan(Money.parse("2.00"))).isFalse();
    }
}
