package io.github.eksllbrsxx.ledger.common;

import java.util.regex.Pattern;

/**
 * An amount of Philippine pesos as whole centavos (ADR-001). Exact: no floating point, and
 * arithmetic that would overflow throws instead of wrapping around.
 *
 * <p>The API uses decimal strings ({@code "1250.50"}). {@link #parse} is strict on purpose: a
 * third decimal, a sign, an exponent or a thousands separator is rejected, never rounded,
 * because a silently rounded amount is a wrong amount.
 */
public record Money(long centavos) implements Comparable<Money> {

    public static final Money ZERO = new Money(0);

    /** Largest amount the API accepts in one request: ₱1,000,000,000.00. Far below the long range. */
    public static final long MAX_INPUT_CENTAVOS = 100_000_000_000L;

    private static final Pattern DECIMAL = Pattern.compile("(0|[1-9][0-9]{0,9})(\\.[0-9]{1,2})?");

    public static Money ofCentavos(long centavos) {
        return new Money(centavos);
    }

    /** Parses a positive amount such as {@code "100"}, {@code "0.5"} or {@code "1250.50"}. */
    public static Money parse(String text) {
        if (text == null || !DECIMAL.matcher(text).matches()) {
            throw new InvalidAmountException("Use a positive amount with at most two decimals, like \"1250.50\".");
        }

        var dot = text.indexOf('.');
        long pesos = Long.parseLong(dot < 0 ? text : text.substring(0, dot));
        long centavos = 0;
        if (dot >= 0) {
            var fraction = text.substring(dot + 1);
            centavos = Long.parseLong(fraction.length() == 1 ? fraction + "0" : fraction);
        }

        var amount = Math.addExact(Math.multiplyExact(pesos, 100), centavos);
        if (amount == 0) {
            throw new InvalidAmountException("The amount must be more than zero.");
        }

        if (amount > MAX_INPUT_CENTAVOS) {
            throw new InvalidAmountException("The amount is too large.");
        }

        return new Money(amount);
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(centavos, other.centavos));
    }

    public Money minus(Money other) {
        return new Money(Math.subtractExact(centavos, other.centavos));
    }

    public Money negate() {
        return new Money(Math.negateExact(centavos));
    }

    public boolean isNegative() {
        return centavos < 0;
    }

    public boolean isGreaterThan(Money other) {
        return centavos > other.centavos;
    }

    @Override
    public int compareTo(Money other) {
        return Long.compare(centavos, other.centavos);
    }

    /** Always two decimals, a minus sign for negative amounts, no thousands separators: {@code "-1250.05"}. */
    @Override
    public String toString() {
        // Unsigned division: for Long.MIN_VALUE, -centavos overflows to itself, which read unsigned is the right magnitude.
        var magnitude = centavos < 0 ? -centavos : centavos;
        return (centavos < 0 ? "-" : "") + Long.toUnsignedString(Long.divideUnsigned(magnitude, 100)) + "."
                + String.format("%02d", Long.remainderUnsigned(magnitude, 100));
    }

    /** Thrown for text that is not an acceptable amount. The API turns it into a 400. */
    public static final class InvalidAmountException extends IllegalArgumentException {
        InvalidAmountException(String message) {
            super(message);
        }
    }
}
