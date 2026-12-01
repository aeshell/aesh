package org.aesh.charts.barchart;

import java.util.ArrayList;
import java.util.List;

import org.aesh.charts.canvas.BlockEncoder;
import org.aesh.charts.canvas.Canvas;
import org.aesh.charts.common.ChartStyle;
import org.aesh.charts.common.Numbers;

/**
 * A bar chart that displays values as horizontal or vertical bars.
 * <p>
 * Example:
 *
 * <pre>
 * BarChart chart = BarChart.builder()
 *         .width(40).height(15)
 *         .orientation(Orientation.VERTICAL)
 *         .build();
 * chart.addBar("Q1", 42.5, ANSI.GREEN_TEXT);
 * chart.addBar("Q2", 38.1, ANSI.RED_TEXT);
 * System.out.println(chart.render());
 * </pre>
 */
public class BarChart {

    private final int width;
    private final int height;
    private final ChartStyle style;
    private final Orientation orientation;
    private final boolean showValues;
    private final List<Bar> bars = new ArrayList<>();

    private BarChart(Builder builder) {
        this.width = builder.width;
        this.height = builder.height;
        this.style = builder.style;
        this.orientation = builder.orientation;
        this.showValues = builder.showValues;
    }

    public static Builder builder() {
        return new Builder();
    }

    public BarChart addBar(String label, double value) {
        return addBar(label, value, null);
    }

    public BarChart addBar(String label, double value, String color) {
        bars.add(new Bar(label, value, color));
        return this;
    }

    /**
     * Render the bar chart to a multi-line string.
     */
    public String render() {
        if (bars.isEmpty())
            return "";

        if (orientation == Orientation.VERTICAL) {
            return renderVertical();
        } else {
            return renderHorizontal();
        }
    }

    private String renderVertical() {
        double minValue = Double.POSITIVE_INFINITY;
        double maxValue = Double.NEGATIVE_INFINITY;
        for (Bar bar : bars) {
            minValue = Math.min(minValue, bar.value);
            maxValue = Math.max(maxValue, bar.value);
        }
        if (Double.isInfinite(minValue))
            minValue = 0;
        if (Double.isInfinite(maxValue))
            maxValue = 1;
        if (maxValue == 0)
            maxValue = 1;

        // All-non-positive data scales within [min, max] (barFraction), so
        // the bottom of the plot is the minimum, not zero: label the axis
        // with the actual range endpoints (#803)
        double bottomValue = maxValue > 0 ? 0 : minValue;
        String maxLabel = formatValue(maxValue);
        String minLabel = formatValue(bottomValue);

        // Layout: Y-axis labels (left) + bars + gap + labels (bottom)
        int yAxisWidth = Math.max(maxLabel.length(), minLabel.length()) + 1;
        int barAreaWidth = width - yAxisWidth;
        int barWidth = Math.max(1, (barAreaWidth - bars.size()) / bars.size());
        int gap = 1;
        // Clamp so a too-short chart still draws its axis; Canvas clipping
        // absorbs the rows that do not fit (#803)
        int plotHeight = Math.max(1, height - 2); // bottom row for labels

        Canvas canvas = new Canvas(width, height);

        // Draw Y-axis. The horizontal line starts right of the corner so
        // the corner glyph survives (#803).
        canvas.verticalLine(yAxisWidth - 1, 0, plotHeight, style.verticalLine());
        canvas.horizontalLine(yAxisWidth, plotHeight, barAreaWidth, style.horizontalLine());
        canvas.set(yAxisWidth - 1, plotHeight, style.cornerBottomLeft());

        // Y-axis labels: the range endpoints
        canvas.writeString(yAxisWidth - 1 - minLabel.length(), plotHeight - 1, minLabel);
        canvas.writeString(yAxisWidth - 1 - maxLabel.length(), 0, maxLabel);

        // Draw bars
        for (int i = 0; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            int barX = yAxisWidth + i * (barWidth + gap);
            double fraction = barFraction(bar.value, minValue, maxValue);
            int barHeight = (int) (fraction * plotHeight);

            // Use block elements for sub-cell resolution at the top
            double fractionalHeight = fraction * plotHeight;
            int fullCells = (int) fractionalHeight;
            double remainder = fractionalHeight - fullCells;

            // Draw full cells
            char fillChar = style == ChartStyle.ASCII ? '#' : BlockEncoder.FULL_BLOCK;
            for (int row = 0; row < fullCells && row < plotHeight; row++) {
                int y = plotHeight - 1 - row;
                for (int col = 0; col < barWidth; col++) {
                    canvas.set(barX + col, y, fillChar, bar.color);
                }
            }

            // Draw partial top cell
            if (remainder > 0 && fullCells < plotHeight) {
                int y = plotHeight - 1 - fullCells;
                char topChar = style == ChartStyle.ASCII ? '.' : BlockEncoder.forFraction(remainder);
                for (int col = 0; col < barWidth; col++) {
                    canvas.set(barX + col, y, topChar, bar.color);
                }
            }

            // Value label above bar; when the bar reaches the top,
            // draw inside the top cell instead of dropping the value.
            // Negative values (which render no bar on a zero baseline)
            // clamp to just above the axis instead of below it (#803)
            if (showValues) {
                String valStr = formatValue(bar.value);
                int valX = barX + (barWidth - valStr.length()) / 2;
                int valY = plotHeight - 1 - Math.max(0, barHeight) - 1;
                if (valY >= 0) {
                    canvas.writeString(valX, valY, valStr);
                } else if (barHeight > 0 && valStr.length() <= barWidth) {
                    canvas.writeString(barX, 0, valStr);
                }
            }

            // Bar label below axis
            if (height - 1 < canvas.height()) {
                String label = bar.label;
                if (label.length() > barWidth + gap) {
                    label = label.substring(0, barWidth);
                }
                int labelX = barX + (barWidth - label.length()) / 2;
                canvas.writeString(labelX, plotHeight + 1, label);
            }
        }

        return canvas.render();
    }

    private String renderHorizontal() {
        double minValue = Double.POSITIVE_INFINITY;
        double maxValue = Double.NEGATIVE_INFINITY;
        for (Bar bar : bars) {
            minValue = Math.min(minValue, bar.value);
            maxValue = Math.max(maxValue, bar.value);
        }
        if (Double.isInfinite(minValue))
            minValue = 0;
        if (Double.isInfinite(maxValue))
            maxValue = 1;
        if (maxValue == 0)
            maxValue = 1;

        int maxLabelLen = 0;
        for (Bar bar : bars)
            maxLabelLen = Math.max(maxLabelLen, bar.label.length());
        // At least one column for the label area: all-empty labels give a
        // zero width, and "%0s" is not a legal format (#803). (The old
        // stream's orElse(3) only fired for an empty bar list, which never
        // reaches here — render() returns "" first.)
        int maxLabelWidth = Math.max(1, maxLabelLen);
        // Never negative: a too-narrow chart renders labels only, the
        // Canvas clips what does not fit (#803)
        int barAreaWidth = Math.max(0, width - maxLabelWidth - 2); // -2 for separator and space

        Canvas canvas = new Canvas(width, bars.size());

        for (int i = 0; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            // Label
            String label = String.format("%" + maxLabelWidth + "s", bar.label);
            canvas.writeString(0, i, label);
            canvas.set(maxLabelWidth, i, style.verticalLine());

            // Bar
            double fraction = barFraction(bar.value, minValue, maxValue);
            int barLength = (int) (fraction * barAreaWidth);
            char fillChar = style == ChartStyle.ASCII ? '#' : BlockEncoder.FULL_BLOCK;
            int barStart = maxLabelWidth + 1;
            for (int col = 0; col < barLength; col++) {
                canvas.set(barStart + col, i, fillChar, bar.color);
            }

            // Value at end of bar; when the bar fills the width,
            // draw inside the bar tail instead of clipping away
            if (showValues) {
                String valStr = " " + formatValue(bar.value);
                if (barStart + barLength + valStr.length() <= width) {
                    canvas.writeString(barStart + barLength, i, valStr);
                } else if (barLength >= valStr.length()) {
                    canvas.writeString(barStart + barLength - valStr.length(), i, valStr);
                }
            }
        }

        return canvas.render();
    }

    /**
     * Fraction of the bar to fill. Positive data scales from a zero baseline;
     * all-non-positive data scales within [min, max] so relative sizes remain
     * visible instead of overflowing. Mixed data keeps the zero baseline
     * (negative bars render empty).
     */
    private static double barFraction(double value, double minValue, double maxValue) {
        if (maxValue <= 0) {
            double range = maxValue - minValue;
            if (range == 0)
                range = 1;
            return (value - minValue) / range;
        }
        return value / maxValue;
    }

    private static String formatValue(double value) {
        if (value == (long) value) {
            return String.valueOf((long) value);
        }
        return Numbers.formatDecimal(value, 1);
    }

    // --- Inner types ---

    private static class Bar {
        final String label;
        final double value;
        final String color;

        Bar(String label, double value, String color) {
            this.label = label;
            this.value = value;
            this.color = color;
        }
    }

    public static class Builder {
        private int width = 40;
        private int height = 15;
        private ChartStyle style = ChartStyle.UNICODE;
        private Orientation orientation = Orientation.VERTICAL;
        private boolean showValues = true;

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

        public Builder orientation(Orientation orientation) {
            this.orientation = orientation;
            return this;
        }

        public Builder showValues(boolean show) {
            this.showValues = show;
            return this;
        }

        public BarChart build() {
            return new BarChart(this);
        }
    }
}
