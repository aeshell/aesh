package org.aesh.charts.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Locale-invariant number formatting for chart labels.
 * <p>
 * {@code String.format("%." + n + "f", v)} with the default locale pulls
 * the JDK's locale provider chain — regex, indy and FFM machinery, ~400
 * classes on a cold render path — and makes chart output differ between
 * machines (decimal comma vs point). This formatter produces the same
 * digits as {@code String.format(Locale.ROOT, ...)} using only
 * {@code java.math}: chart labels are deterministic and the default render
 * path stays free of that machinery (#805). Locale-aware formatting stays
 * available explicitly via {@code Axis.tickFormatter}.
 */
public final class Numbers {

    private Numbers() {
    }

    /**
     * Format a value with the given number of decimals, half-up rounded,
     * always with a {@code '.'} decimal separator — byte-identical to
     * {@code String.format(Locale.ROOT, "%." + decimals + "f", value)} for
     * finite values, and the same {@code NaN}/{@code Infinity} text as
     * {@code %f} for non-finite ones.
     *
     * @param value the value to format
     * @param decimals digits after the decimal point (negative is clamped to 0)
     * @return the formatted label
     */
    public static String formatDecimal(double value, int decimals) {
        if (!Double.isFinite(value))
            return Double.toString(value); // "NaN", "Infinity", "-Infinity"
        BigDecimal rounded = BigDecimal.valueOf(value)
                .setScale(Math.max(0, decimals), RoundingMode.HALF_UP);
        String plain = rounded.toPlainString();
        // %f keeps the sign of negative values that round to zero
        // (-0.04 -> "-0", -0.0 -> "-0.0"); BigDecimal cannot represent
        // negative zero, so restore it
        if (rounded.signum() == 0 && Double.doubleToRawLongBits(value) < 0)
            return "-" + plain;
        return plain;
    }
}
