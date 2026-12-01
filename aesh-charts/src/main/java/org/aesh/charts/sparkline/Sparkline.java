package org.aesh.charts.sparkline;

import java.util.Arrays;
import java.util.List;

import org.aesh.charts.canvas.BlockEncoder;
import org.aesh.charts.common.ChartStyle;

/**
 * A compact inline data visualization using block elements.
 * <p>
 * Example output:
 *
 * <pre>
 * ▁▃█▂▅▆▁█▃
 * </pre>
 * <p>
 * Usage:
 *
 * <pre>
 * Sparkline spark = Sparkline.builder()
 *         .width(20)
 *         .height(1)
 *         .build();
 * spark.addAll(7.81, 3.82, 8.39, 2.06);
 * System.out.println(spark.render());
 * </pre>
 */
public class Sparkline {

    private final int width;
    private final int height;
    private final ChartStyle style;
    private double[] values = new double[16];
    private int valueCount;
    private String color;

    /**
     * ASCII fallback ramp for {@link ChartStyle#ASCII}, mirroring the block
     * element levels: index 0 is empty, 8 is full (#803).
     */
    private static final char[] ASCII_LEVELS = {
            ' ', '.', ':', '-', '=', '+', '*', '#', '@'
    };

    private static final char ASCII_FULL = '@';

    private Sparkline(Builder builder) {
        this.width = builder.width;
        this.height = builder.height;
        this.style = builder.style;
        this.color = builder.color;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Sparkline add(double value) {
        if (valueCount == values.length)
            values = Arrays.copyOf(values, values.length * 2);
        values[valueCount++] = value;
        return this;
    }

    public Sparkline addAll(double... vals) {
        for (double v : vals) {
            add(v);
        }
        return this;
    }

    public Sparkline addAll(List<Double> vals) {
        for (double v : vals) {
            add(v);
        }
        return this;
    }

    /**
     * Render the sparkline to a string.
     */
    public String render() {
        if (valueCount == 0)
            return "";
        double[] vals = valueCount == values.length ? values : Arrays.copyOf(values, valueCount);

        // Determine which values to show (last N if more data than width)
        int dataCount = Math.min(valueCount, width);
        int startIdx = valueCount - dataCount;

        // Find min/max for scaling (note: Double.MIN_VALUE is tiny
        // positive, so max must start at negative infinity for
        // all-negative data)
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (int i = startIdx; i < valueCount; i++) {
            min = Math.min(min, vals[i]);
            max = Math.max(max, vals[i]);
        }
        double range = max - min;
        if (range == 0)
            range = 1;

        if (height == 1) {
            return renderSingleLine(vals, startIdx, dataCount, min, range);
        } else {
            return renderMultiLine(vals, startIdx, dataCount, min, range);
        }
    }

    private String renderSingleLine(double[] vals, int startIdx, int count, double min, double range) {
        StringBuilder sb = new StringBuilder();
        if (color != null)
            sb.append(color);
        for (int i = 0; i < count; i++) {
            double fraction = (vals[startIdx + i] - min) / range;
            sb.append(blockForFraction(fraction));
        }
        if (color != null)
            sb.append("\u001B[0m");
        return sb.toString();
    }

    private String renderMultiLine(double[] vals, int startIdx, int count, double min, double range) {
        // Multi-line sparkline: each column has height cells,
        // each cell uses block elements for sub-cell resolution
        int totalLevels = height * 8; // 8 levels per block character
        StringBuilder sb = new StringBuilder();

        for (int row = 0; row < height; row++) {
            if (row > 0)
                sb.append('\n');
            if (color != null)
                sb.append(color);
            for (int col = 0; col < count; col++) {
                double fraction = (vals[startIdx + col] - min) / range;
                int totalFill = (int) (fraction * totalLevels);
                // This row covers levels: (height - 1 - row) * 8 to (height - row) * 8
                int rowBottom = (height - 1 - row) * 8;
                int fillInRow = totalFill - rowBottom;
                if (fillInRow <= 0) {
                    sb.append(' ');
                } else if (fillInRow >= 8) {
                    sb.append(style == ChartStyle.ASCII ? ASCII_FULL : BlockEncoder.FULL_BLOCK);
                } else {
                    sb.append(blockForLevel(fillInRow));
                }
            }
            if (color != null)
                sb.append("\u001B[0m");
        }
        return sb.toString();
    }

    /** Block character for a fraction, honoring the ASCII style (#803). */
    private char blockForFraction(double fraction) {
        if (style == ChartStyle.ASCII)
            return asciiForLevel(BlockEncoder.levelForFraction(fraction));
        return BlockEncoder.forFraction(fraction);
    }

    /** Block character for a fill level (0-8), honoring the ASCII style (#803). */
    private char blockForLevel(int level) {
        if (style == ChartStyle.ASCII)
            return asciiForLevel(level);
        return BlockEncoder.forLevel(level);
    }

    private static char asciiForLevel(int level) {
        if (level < 0)
            return ' ';
        if (level >= ASCII_LEVELS.length)
            return ASCII_FULL;
        return ASCII_LEVELS[level];
    }

    public static class Builder {
        private int width = 20;
        private int height = 1;
        private ChartStyle style = ChartStyle.UNICODE;
        private String color;

        public Builder width(int width) {
            if (width <= 0)
                throw new IllegalArgumentException("width must be positive, got: " + width);
            this.width = width;
            return this;
        }

        public Builder height(int height) {
            if (height <= 0)
                throw new IllegalArgumentException("height must be positive, got: " + height);
            this.height = height;
            return this;
        }

        public Builder style(ChartStyle style) {
            this.style = style;
            return this;
        }

        public Builder color(String color) {
            this.color = color;
            return this;
        }

        public Sparkline build() {
            return new Sparkline(this);
        }
    }
}
