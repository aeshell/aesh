package org.aesh.charts.common;

import static org.junit.Assert.assertEquals;

import java.util.Locale;

import org.junit.Test;

/**
 * The locale-invariant tick label formatter (#805). The oracle is
 * {@code String.format(Locale.ROOT, ...)} — still available in a test JVM,
 * it is the strongest specification of the contract the formatter must
 * reproduce without pulling the locale provider machinery.
 */
public class NumbersTest {

    private static final double[] VALUES = {
            0, 1, -1, 0.5, -0.5, 35.0, 35.05, 35.12, 35.15, 0.05, 0.15,
            -0.04, -0.05, 0.125, 0.135, 1.005, 2.5, -2.5, 999.999, 1000.0,
            123456789.987, 0.001, 1e15, 1.23e-8, 9.9999, -9.9999,
            1718456730000.0, 0.1, 0.2, 0.3, -0.0, -0.04, -0.001,
    };

    private static final int[] DECIMALS = { 0, 1, 2, 3, 6 };

    @Test
    public void testFormatDecimalMatchesRootLocaleFormat() {
        for (double v : VALUES) {
            for (int n : DECIMALS) {
                String expected = String.format(Locale.ROOT, "%." + n + "f", v);
                assertEquals("value=" + v + ", decimals=" + n,
                        expected, Numbers.formatDecimal(v, n));
            }
        }
    }

    @Test
    public void testNonFiniteMatchesFormatOutput() {
        assertEquals(String.format(Locale.ROOT, "%.1f", Double.NaN),
                Numbers.formatDecimal(Double.NaN, 1));
        assertEquals(String.format(Locale.ROOT, "%.1f", Double.POSITIVE_INFINITY),
                Numbers.formatDecimal(Double.POSITIVE_INFINITY, 1));
        assertEquals(String.format(Locale.ROOT, "%.1f", Double.NEGATIVE_INFINITY),
                Numbers.formatDecimal(Double.NEGATIVE_INFINITY, 1));
    }

    @Test
    public void testAlwaysDotSeparator() {
        // The whole point: identical output regardless of the default locale
        assertEquals("35.0", Numbers.formatDecimal(35.0, 1));
        assertEquals("35.1", Numbers.formatDecimal(35.05, 1));
        assertEquals("0.13", Numbers.formatDecimal(0.125, 2));
    }
}
