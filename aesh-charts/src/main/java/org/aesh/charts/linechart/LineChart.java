package org.aesh.charts.linechart;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.aesh.charts.axis.Axis;
import org.aesh.charts.canvas.BrailleEncoder;
import org.aesh.charts.canvas.Canvas;
import org.aesh.charts.common.AnsiText;
import org.aesh.charts.common.ChartStyle;
import org.aesh.charts.common.DataSeries;
import org.aesh.charts.common.HorizontalLine;
import org.aesh.charts.common.Legend;
import org.aesh.charts.common.LineStyle;
import org.aesh.charts.common.Marker;
import org.aesh.charts.common.Scale;

/**
 * A line chart that plots one or more data series on a 2D grid.
 * <p>
 * Supports multiple rendering modes (ASCII, Unicode, Braille),
 * multiple series with colors and line styles, and viewport scrolling
 * for data that exceeds the terminal width.
 * <p>
 * Example:
 *
 * <pre>
 * LineChart chart = LineChart.builder()
 *         .width(60).height(15)
 *         .style(ChartStyle.BRAILLE)
 *         .xLabel("Time").yLabel("CPU %")
 *         .build();
 * chart.addSeries(cpuData);
 * System.out.println(chart.render());
 * </pre>
 */
public class LineChart {

    private final int width;
    private final int height;
    private final ChartStyle style;
    private final String title;
    private final String xLabel;
    private final String yLabel;
    private final Scale xScale;
    private final Scale yScale;
    private final Function<Double, String> xTickFormatter;
    private final Function<Double, String> yTickFormatter;
    private final Double xRangeMin, xRangeMax, yRangeMin, yRangeMax;
    private final List<DataSeries> seriesList = new ArrayList<>();
    private final List<Marker> markers = new ArrayList<>();
    private final List<HorizontalLine> horizontalLines = new ArrayList<>();
    private boolean showLegend = true;

    // Viewport for scrolling
    private int viewportStart = -1; // -1 = auto (show latest)
    private int viewportSize = -1; // -1 = fit to width

    protected LineChart(Builder builder) {
        this.width = builder.width;
        this.height = builder.height;
        this.style = builder.style;
        this.title = builder.title;
        this.xLabel = builder.xLabel;
        this.yLabel = builder.yLabel;
        this.xScale = builder.xScale;
        this.yScale = builder.yScale;
        this.xTickFormatter = builder.xTickFormatter;
        this.yTickFormatter = builder.yTickFormatter;
        this.xRangeMin = builder.xRangeMin;
        this.xRangeMax = builder.xRangeMax;
        this.yRangeMin = builder.yRangeMin;
        this.yRangeMax = builder.yRangeMax;
        this.showLegend = builder.showLegend;
        if (builder.viewportSize > 0)
            this.viewportSize = builder.viewportSize;
    }

    public static Builder builder() {
        return new Builder();
    }

    public LineChart addSeries(DataSeries series) {
        seriesList.add(series);
        return this;
    }

    public List<DataSeries> seriesList() {
        return seriesList;
    }

    /**
     * Add a marker to highlight a specific data point.
     * Used for change detection alerts, regression markers, etc.
     */
    public LineChart addMarker(Marker marker) {
        markers.add(marker);
        return this;
    }

    /**
     * Add a horizontal reference line (threshold, baseline, target).
     */
    public LineChart addHorizontalLine(HorizontalLine line) {
        horizontalLines.add(line);
        return this;
    }

    // --- Viewport scrolling ---

    public void scrollLeft(int amount) {
        if (amount < 0)
            throw new IllegalArgumentException("amount must be non-negative, got: " + amount);
        if (viewportStart < 0)
            viewportStart = computeAutoViewportStart();
        viewportStart = Math.max(0, viewportStart - amount);
    }

    public void scrollRight(int amount) {
        if (amount < 0)
            throw new IllegalArgumentException("amount must be non-negative, got: " + amount);
        if (viewportStart < 0)
            viewportStart = computeAutoViewportStart();
        int maxSize = maxSeriesSize();
        int maxStart = Math.max(0, maxSize - (viewportSize > 0 ? viewportSize : maxSize));
        viewportStart = Math.min(viewportStart + amount, maxStart);
    }

    public void scrollToStart() {
        viewportStart = 0;
    }

    public void scrollToEnd() {
        viewportStart = -1;
    }

    public void setViewportSize(int size) {
        if (size == 0 || size < -1)
            throw new IllegalArgumentException(
                    "viewportSize must be positive or -1 (unset), got: " + size);
        this.viewportSize = size;
    }

    /**
     * Render the chart to a multi-line string.
     */
    public String render() {
        if (seriesList.isEmpty())
            return "";

        // Compute Y-axis range across all series
        Axis yAxis = new Axis().scale(yScale);
        if (yLabel != null)
            yAxis.label(yLabel);
        if (yTickFormatter != null)
            yAxis.tickFormatter(yTickFormatter);
        double yMin = Double.MAX_VALUE, yMax = -Double.MAX_VALUE;
        for (DataSeries s : seriesList) {
            // An empty series contributes no bounds: its min/max fallbacks
            // would drag the range to 0 (#803)
            if (s.size() == 0)
                continue;
            yMin = Math.min(yMin, s.yMin());
            yMax = Math.max(yMax, s.yMax());
        }
        // Include horizontal lines and markers in Y range
        for (HorizontalLine hl : horizontalLines) {
            if (!Double.isFinite(hl.yValue()))
                continue;
            yMin = Math.min(yMin, hl.yValue());
            yMax = Math.max(yMax, hl.yValue());
        }
        for (Marker m : markers) {
            if (!Double.isFinite(m.y()))
                continue;
            yMin = Math.min(yMin, m.y());
            yMax = Math.max(yMax, m.y());
        }
        // Nothing contributed any data: keep the old empty-chart behavior
        // (a small 0-centered range) instead of sentinel values
        if (yMin == Double.MAX_VALUE && yMax == -Double.MAX_VALUE) {
            yMin = 0;
            yMax = 0;
        }
        yAxis.autoRange(yMin, yMax);
        // Apply explicit Y bounds if set, overriding auto-range (#590)
        if (yRangeMin != null)
            yAxis.min(yRangeMin);
        if (yRangeMax != null)
            yAxis.max(yRangeMax);

        // Compute X-axis range
        Axis xAxis = new Axis().scale(xScale);
        if (xLabel != null)
            xAxis.label(xLabel);
        Function<Double, String> xFormatter = resolveXTickFormatter();
        if (xFormatter != null)
            xAxis.tickFormatter(xFormatter);
        double xMin = Double.MAX_VALUE, xMax = -Double.MAX_VALUE;
        for (DataSeries s : seriesList) {
            if (s.size() == 0)
                continue;
            xMin = Math.min(xMin, s.xMin());
            xMax = Math.max(xMax, s.xMax());
        }
        if (xMin == Double.MAX_VALUE && xMax == -Double.MAX_VALUE) {
            xMin = 0;
            xMax = 0;
        }

        // Apply viewport to narrow the X range to the visible window (#594)
        boolean viewportActive = false;
        if (viewportSize > 0 && !seriesList.isEmpty()) {
            int maxDataSize = maxSeriesSize();
            int effectiveStart = viewportStart >= 0
                    ? viewportStart
                    : Math.max(0, maxDataSize - viewportSize);
            int effectiveEnd = Math.min(effectiveStart + viewportSize, maxDataSize);
            // Maintain consistent window size at data boundaries (#597)
            if (effectiveEnd - effectiveStart < viewportSize && effectiveStart > 0) {
                effectiveStart = Math.max(0, effectiveEnd - viewportSize);
            }
            if (effectiveStart < maxDataSize && effectiveEnd > effectiveStart) {
                // Window bounds are the union across all series. In auto
                // mode ("show latest") each series contributes its own
                // latest points so short series stay visible instead of
                // falling outside the global index window; with an explicit
                // start the global indexes apply per series. This keeps
                // series with different lengths or x-offsets sharing one
                // visible window instead of following series 0 only.
                boolean auto = viewportStart < 0;
                double winMin = Double.MAX_VALUE, winMax = -Double.MAX_VALUE;
                for (DataSeries s : seriesList) {
                    int sStart = auto ? Math.max(0, s.size() - viewportSize)
                            : Math.min(effectiveStart, s.size());
                    int sEnd = auto ? s.size() : Math.min(effectiveEnd, s.size());
                    if (sStart < sEnd && sStart < s.size()) {
                        winMin = Math.min(winMin, s.xAt(sStart));
                        winMax = Math.max(winMax, s.xAt(sEnd - 1));
                    }
                }
                if (winMin <= winMax) {
                    xMin = winMin;
                    xMax = winMax;
                    viewportActive = true;
                }
            }
        }

        xAxis.autoRange(xMin, xMax);
        // When viewport is active, clamp the axis range back to the viewport
        // data bounds so autoRange nice-number rounding does not widen the
        // visible window and include extra data points (#597)
        if (viewportActive) {
            if (xAxis.min() < xMin)
                xAxis.min(xMin);
            if (xAxis.max() > xMax)
                xAxis.max(xMax);
        }
        // Apply explicit X bounds if set, overriding auto-range (#590)
        if (xRangeMin != null)
            xAxis.min(xRangeMin);
        if (xRangeMax != null)
            xAxis.max(xRangeMax);

        // When viewport is active, recompute Y range from visible data only (#594)
        if (viewportSize > 0) {
            yMin = Double.MAX_VALUE;
            yMax = -Double.MAX_VALUE;
            for (DataSeries s : seriesList) {
                for (int i = 0; i < s.size(); i++) {
                    double x = s.xAt(i);
                    double y = s.yAt(i);
                    if (x >= xAxis.min() && x <= xAxis.max() && Double.isFinite(y)) {
                        yMin = Math.min(yMin, y);
                        yMax = Math.max(yMax, y);
                    }
                }
            }
            for (HorizontalLine hl : horizontalLines) {
                if (Double.isFinite(hl.yValue())) {
                    yMin = Math.min(yMin, hl.yValue());
                    yMax = Math.max(yMax, hl.yValue());
                }
            }
            for (Marker m : markers) {
                if (Double.isFinite(m.x()) && Double.isFinite(m.y())
                        && m.x() >= xAxis.min() && m.x() <= xAxis.max()) {
                    yMin = Math.min(yMin, m.y());
                    yMax = Math.max(yMax, m.y());
                }
            }
            if (yMin == Double.MAX_VALUE) {
                yMin = 0;
                yMax = 1;
            }
            yAxis.autoRange(yMin, yMax);
            if (yRangeMin != null)
                yAxis.min(yRangeMin);
            if (yRangeMax != null)
                yAxis.max(yRangeMax);
        }

        // Layout: title (1 line) + legend (1 line) + plot area + x-axis (2-3 lines)
        int yAxisWidth = yAxis.labelWidth();
        int plotWidth = width - yAxisWidth - 1;
        int titleHeight = (title != null && !title.isEmpty()) ? 1 : 0;
        boolean anyMarkerLegend = false;
        for (Marker m : markers) {
            if (m.legendName() != null && !m.legendName().isEmpty()) {
                anyMarkerLegend = true;
                break;
            }
        }
        int legendHeight = (showLegend && (seriesList.size() > 1 || anyMarkerLegend)) ? 1 : 0;
        int xAxisHeight = 2 + (xLabel != null ? 1 : 0);
        int plotHeight = height - titleHeight - legendHeight - xAxisHeight;
        if (plotWidth < 5 || plotHeight < 3)
            return "Chart too small";

        int totalHeight = height;
        Canvas canvas = new Canvas(width, totalHeight, style == ChartStyle.BRAILLE);

        // Render title centered at the top (#588)
        if (title != null && !title.isEmpty()) {
            int titleStart = (width - title.length()) / 2;
            if (titleStart < 0)
                titleStart = 0;
            canvas.writeString(titleStart, 0, title);
        }

        int plotLeft = yAxisWidth + 1;
        int plotRight = plotLeft + plotWidth - 1;
        int plotTop = titleHeight + legendHeight;
        int plotBottom = plotTop + plotHeight - 1;

        // Draw axes
        yAxis.drawYAxis(canvas, plotLeft - 1, plotTop, plotBottom, style);
        xAxis.drawXAxis(canvas, plotLeft - 1, plotRight, plotBottom + 1, style);

        // Draw horizontal reference lines (behind data), merging
        // co-located labels so they don't overwrite each other
        drawHorizontalLines(canvas, yAxis, plotLeft, plotRight, plotTop, plotBottom);

        // Plot each series
        for (DataSeries series : seriesList) {
            plotSeries(canvas, series, xAxis, yAxis, plotLeft, plotRight, plotTop, plotBottom);
        }

        // Draw markers (on top of data) with collision avoidance
        drawMarkers(canvas, xAxis, yAxis, plotLeft, plotRight, plotTop, plotBottom);

        // Draw legend (series + marker entries). Plain loops, no streams:
        // the first lambda on a render path spins LambdaMetafactory and the
        // Class-File API (~130 classes) (#804).
        if (showLegend && (seriesList.size() > 1 || anyMarkerLegend)) {
            List<String> names = new ArrayList<>(seriesList.size());
            List<String> colors = new ArrayList<>(seriesList.size());
            for (DataSeries s : seriesList) {
                names.add(s.name());
                colors.add(s.color());
            }
            String legend = Legend.render(names, colors, style, markers);
            // Center the legend
            int legendX = plotLeft + (plotWidth - AnsiText.visibleLength(legend)) / 2;
            if (legendX < 0)
                legendX = 0;
            // Write legend below title (if present), otherwise at row 0.
            // ANSI-aware: legend colors style cells, escape sequences must
            // not occupy canvas columns or clip names off the edge (#802).
            canvas.writeAnsiString(legendX, titleHeight, legend);
        }

        return canvas.render();
    }

    /**
     * Plot a single data series onto the canvas.
     */
    protected void plotSeries(Canvas canvas, DataSeries series,
            Axis xAxis, Axis yAxis,
            int plotLeft, int plotRight, int plotTop, int plotBottom) {

        // Row/column count of the plot area: plotBottom and plotRight are
        // inclusive cell indexes, so both dimensions count the same way.
        // Cell-space scaling below uses (dimension - 1) so extreme values
        // land on the boundary cells; the braille sub-cell grid uses the
        // full count so every row, including the bottom one, is reachable
        // (#802).
        int plotWidth = plotRight - plotLeft + 1;
        int plotHeight = plotBottom - plotTop + 1;

        if (style == ChartStyle.BRAILLE) {
            plotBraille(canvas, series, xAxis, yAxis,
                    plotLeft, plotTop, plotWidth, plotHeight);
        } else {
            plotStandard(canvas, series, xAxis, yAxis,
                    plotLeft, plotTop, plotWidth, plotHeight);
        }
    }

    private void plotBraille(Canvas canvas, DataSeries series,
            Axis xAxis, Axis yAxis,
            int plotLeft, int plotTop, int plotWidth, int plotHeight) {

        int subWidth = plotWidth * BrailleEncoder.CELL_WIDTH;
        int subHeight = plotHeight * BrailleEncoder.CELL_HEIGHT;
        String color = series.color();

        // Clip rectangle in sub-pixel coordinates
        int clipMinX = plotLeft * BrailleEncoder.CELL_WIDTH;
        int clipMaxX = clipMinX + subWidth - 1;
        int clipMinY = plotTop * BrailleEncoder.CELL_HEIGHT;
        int clipMaxY = clipMinY + subHeight - 1;

        int prevSubX = 0, prevSubY = 0;
        boolean prevValid = false;

        for (int i = 0; i < series.size(); i++) {
            double xNorm = xAxis.normalize(series.xAt(i));
            double yNorm = yAxis.normalize(series.yAt(i));
            if (!Double.isFinite(xNorm) || !Double.isFinite(yNorm)) {
                // A non-finite value has no position and breaks the line:
                // no dot and no segment through the gap (#803)
                prevValid = false;
                continue;
            }

            int subX = clipMinX + (int) (xNorm * (subWidth - 1));
            // Y is inverted: top = 0, bottom = max
            int subY = clipMinY + (int) ((1.0 - yNorm) * (subHeight - 1));

            boolean inBounds = subX >= clipMinX && subX <= clipMaxX
                    && subY >= clipMinY && subY <= clipMaxY;

            // Draw the data point dot only if inside the clip area
            if (inBounds && shouldDraw(series.lineStyle(), i)) {
                canvas.setBrailleDot(subX, subY, color);
            }

            // Draw line segments between consecutive points.
            // Allow segments where one endpoint is outside the clip area so
            // lines are not cut short at viewport edges. Clamp endpoints to
            // a margin around the clip rectangle to avoid pathologically long
            // Bresenham walks for distant off-screen points.
            if (prevValid) {
                int x0 = Math.max(clipMinX - subWidth, Math.min(clipMaxX + subWidth, prevSubX));
                int y0 = Math.max(clipMinY - subHeight, Math.min(clipMaxY + subHeight, prevSubY));
                int x1 = Math.max(clipMinX - subWidth, Math.min(clipMaxX + subWidth, subX));
                int y1 = Math.max(clipMinY - subHeight, Math.min(clipMaxY + subHeight, subY));
                drawBrailleLine(canvas, x0, y0, x1, y1, color, series.lineStyle(), i,
                        clipMinX, clipMinY, clipMaxX, clipMaxY);
            }

            prevSubX = subX;
            prevSubY = subY;
            prevValid = true;
        }
    }

    private void drawBrailleLine(Canvas canvas, int x0, int y0, int x1, int y1,
            String color, LineStyle lineStyle, int pointIndex,
            int clipMinX, int clipMinY, int clipMaxX, int clipMaxY) {
        // Bresenham's line algorithm for braille sub-cells
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int step = 0;

        while (true) {
            // Only draw within the plot clip rectangle (#596)
            if (x0 >= clipMinX && x0 <= clipMaxX && y0 >= clipMinY && y0 <= clipMaxY
                    && shouldDraw(lineStyle, pointIndex + step)) {
                canvas.setBrailleDot(x0, y0, color);
            }
            if (x0 == x1 && y0 == y1)
                break;
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x0 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y0 += sy;
            }
            step++;
        }
    }

    private void plotStandard(Canvas canvas, DataSeries series,
            Axis xAxis, Axis yAxis,
            int plotLeft, int plotTop, int plotWidth, int plotHeight) {

        String color = series.color();
        char dot = style.dot();

        for (int i = 0; i < series.size(); i++) {
            if (!shouldDraw(series.lineStyle(), i))
                continue;

            double xNorm = xAxis.normalize(series.xAt(i));
            double yNorm = yAxis.normalize(series.yAt(i));

            // Skip non-finite values: they have no position, and the
            // range checks below do not catch NaN (#803)
            if (!Double.isFinite(xNorm) || !Double.isFinite(yNorm))
                continue;

            // Skip data points outside the visible range
            if (xNorm < 0.0 || xNorm > 1.0 || yNorm < 0.0 || yNorm > 1.0)
                continue;

            int cellX = plotLeft + (int) (xNorm * (plotWidth - 1));
            int cellY = plotTop + (int) ((1.0 - yNorm) * (plotHeight - 1));

            canvas.set(cellX, cellY, dot, color);
        }
    }

    /**
     * Draw all markers with collision avoidance: co-located markers are merged
     * (joined labels), and labels that would overlap are offset to adjacent
     * free rows. When no free row exists within the plot area, the label is
     * dropped (the symbol is still rendered).
     */
    private void drawMarkers(Canvas canvas, Axis xAxis, Axis yAxis,
            int plotLeft, int plotRight, int plotTop, int plotBottom) {

        if (markers.isEmpty())
            return;

        int plotWidth = plotRight - plotLeft + 1;
        int plotHeight = plotBottom - plotTop + 1;

        // 1. Map each marker to its grid cell and merge co-located ones.
        Map<Long, MergedMarker> cellMap = new LinkedHashMap<>();
        for (Marker marker : markers) {
            double xNorm = xAxis.normalize(marker.x());
            double yNorm = yAxis.normalize(marker.y());
            if (!Double.isFinite(xNorm) || !Double.isFinite(yNorm))
                continue;
            int cellX = plotLeft + (int) (xNorm * (plotWidth - 1));
            int cellY = plotTop + (int) ((1.0 - yNorm) * (plotHeight - 1));
            if (cellX < plotLeft || cellX > plotRight || cellY < plotTop || cellY > plotBottom)
                continue;
            long key = ((long) cellY << 32) | (cellX & 0xFFFFFFFFL);
            MergedMarker merged = cellMap.get(key);
            if (merged == null) {
                cellMap.put(key, new MergedMarker(cellX, cellY, marker));
            } else {
                merged.merge(marker);
            }
        }

        // 2. Sort by Y descending (bottom-up) so lower markers pick rows first.
        // A named comparator, not a lambda: the render path must spin no
        // LambdaMetafactory (#804).
        List<MergedMarker> sorted = new ArrayList<>(cellMap.values());
        sorted.sort(BY_CELL_Y_DESCENDING);

        // 3. Track occupied label regions: list of (row, startCol, endCol).
        List<int[]> occupied = new ArrayList<>();

        // 4a. Draw every symbol first and register its cell as occupied, so
        // no later label can overwrite a marker symbol (#803).
        for (MergedMarker mm : sorted) {
            char symbol = style == ChartStyle.ASCII ? 'X' : mm.symbol;
            canvas.set(mm.cellX, mm.cellY, symbol, mm.color);
            occupied.add(new int[] { mm.cellY, mm.cellX, mm.cellX });
        }

        // 4b. Place labels, avoiding marker symbols and other labels.
        for (MergedMarker mm : sorted) {
            String label = mm.label;
            if (label == null || label.isEmpty())
                continue;

            int labelX = computeLabelX(mm.cellX, label.length(), plotLeft, plotRight);
            int labelEndX = labelX + label.length() - 1;
            int labelY = findFreeRow(mm.cellY, labelX, labelEndX, occupied,
                    plotTop, plotBottom);
            if (labelY >= 0) {
                canvas.writeString(labelX, labelY, label, mm.color);
                occupied.add(new int[] { labelY, labelX, labelEndX });
            }
            // else: no free row — label suppressed, symbol still visible
        }
    }

    private int computeLabelX(int cellX, int labelLen, int plotLeft, int plotRight) {
        int labelX = cellX - labelLen / 2;
        // Clamp right first, then left: a label wider than the plot then
        // starts at plotLeft (clipped at the canvas edge) instead of
        // escaping left over the Y-axis (#803)
        if (labelX + labelLen - 1 > plotRight)
            labelX = plotRight - labelLen + 1;
        if (labelX < plotLeft)
            labelX = plotLeft;
        return labelX;
    }

    /**
     * Scan for a free row near {@code markerY} that doesn't overlap any
     * existing label region horizontally. Tries above first, then below,
     * expanding outward. Returns -1 if no row is available.
     */
    private int findFreeRow(int markerY, int startCol, int endCol,
            List<int[]> occupied, int plotTop, int plotBottom) {
        for (int offset = 1; offset <= plotBottom - plotTop; offset++) {
            int above = markerY - offset;
            if (above >= plotTop && !overlaps(above, startCol, endCol, occupied))
                return above;
            int below = markerY + offset;
            if (below <= plotBottom && !overlaps(below, startCol, endCol, occupied))
                return below;
        }
        return -1;
    }

    private boolean overlaps(int row, int startCol, int endCol, List<int[]> occupied) {
        for (int[] region : occupied) {
            if (region[0] == row && region[1] <= endCol && region[2] >= startCol)
                return true;
        }
        return false;
    }

    /**
     * Accumulator for markers that map to the same grid cell.
     * Joins labels with ", " and keeps the first marker's symbol and color.
     */
    private static class MergedMarker {
        final int cellX;
        final int cellY;
        char symbol;
        String color;
        String label;

        MergedMarker(int cellX, int cellY, Marker first) {
            this.cellX = cellX;
            this.cellY = cellY;
            this.symbol = first.symbol();
            this.color = first.color();
            this.label = first.label();
        }

        void merge(Marker other) {
            String otherLabel = other.label();
            if (otherLabel != null && !otherLabel.isEmpty()) {
                if (label == null || label.isEmpty())
                    label = otherLabel;
                else
                    label = label + ", " + otherLabel;
            }
        }
    }

    /**
     * Draw horizontal reference lines, grouping by grid row so co-located
     * labels are merged instead of overwriting each other.
     */
    private void drawHorizontalLines(Canvas canvas, Axis yAxis,
            int plotLeft, int plotRight, int plotTop, int plotBottom) {

        int plotHeight = plotBottom - plotTop + 1;
        Map<Integer, List<HorizontalLine>> byRow = new LinkedHashMap<>();
        for (HorizontalLine hline : horizontalLines) {
            double yNorm = yAxis.normalize(hline.yValue());
            int cellY = plotTop + (int) ((1.0 - yNorm) * (plotHeight - 1));
            if (cellY < plotTop || cellY > plotBottom)
                continue;
            // Get-or-create without a lambda (#804)
            List<HorizontalLine> group = byRow.get(cellY);
            if (group == null) {
                group = new ArrayList<>();
                byRow.put(cellY, group);
            }
            group.add(hline);
        }

        for (Map.Entry<Integer, List<HorizontalLine>> group : byRow.entrySet()) {
            int cellY = group.getKey();
            List<HorizontalLine> lines = group.getValue();
            for (HorizontalLine hline : lines)
                drawHorizontalLineGlyphs(canvas, hline, cellY, plotLeft, plotRight);
            drawHorizontalLineLabel(canvas, lines, cellY, plotLeft, plotRight);
        }
    }

    private void drawHorizontalLineGlyphs(Canvas canvas, HorizontalLine hline,
            int cellY, int plotLeft, int plotRight) {
        char lineChar;
        if (hline.dashed()) {
            lineChar = style == ChartStyle.ASCII ? '-' : '\u2504'; // ┄ dashed
        } else {
            lineChar = style.horizontalLine();
        }

        for (int x = plotLeft; x <= plotRight; x++) {
            // Only draw if cell is empty (don't overwrite data points)
            if (canvas.get(x, cellY) == ' ') {
                canvas.set(x, cellY, lineChar, hline.color());
            }
        }
    }

    private void drawHorizontalLineLabel(Canvas canvas, List<HorizontalLine> lines,
            int cellY, int plotLeft, int plotRight) {
        StringBuilder label = new StringBuilder();
        String color = null;
        for (HorizontalLine hline : lines) {
            String lineLabel = hline.label();
            if (lineLabel == null || lineLabel.isEmpty())
                continue;
            if (label.length() > 0)
                label.append(", ");
            else
                color = hline.color();
            label.append(lineLabel);
        }
        if (label.length() == 0)
            return;
        // Draw label at the right end
        int labelX = plotRight - label.length();
        if (labelX > plotLeft) {
            canvas.writeString(labelX, cellY, label.toString(), color);
        }
    }

    private static boolean shouldDraw(LineStyle lineStyle, int index) {
        switch (lineStyle) {
            case DASHED:
                return index % 2 == 0;
            case DOTTED:
                return index % 3 == 0;
            default:
                return true;
        }
    }

    /**
     * The X-axis tick formatter to use for this render. Subclasses may
     * resolve it dynamically from the data ({@link TimeSeriesChart} picks a
     * time format from the visible time span); the builder-set formatter,
     * when present, always wins (#802).
     */
    protected Function<Double, String> resolveXTickFormatter() {
        return xTickFormatter;
    }

    private int computeAutoViewportStart() {
        if (viewportSize <= 0)
            return 0;
        // Auto mode: show the latest data points
        return Math.max(0, maxSeriesSize() - viewportSize);
    }

    /** Largest series size, via a plain loop (#804). */
    private int maxSeriesSize() {
        int max = 0;
        for (DataSeries s : seriesList)
            max = Math.max(max, s.size());
        return max;
    }

    /** Bottom-up marker ordering; a class, not a lambda (#804). */
    private static final Comparator<MergedMarker> BY_CELL_Y_DESCENDING = new Comparator<MergedMarker>() {
        @Override
        public int compare(MergedMarker a, MergedMarker b) {
            return Integer.compare(b.cellY, a.cellY);
        }
    };

    // --- Builder ---

    public static class Builder {
        private int width = 60;
        private int height = 15;
        private ChartStyle style = ChartStyle.UNICODE;
        private String title;
        private String xLabel;
        private String yLabel;
        private Scale xScale = Scale.LINEAR;
        private Scale yScale = Scale.LINEAR;
        private Function<Double, String> xTickFormatter;
        private Function<Double, String> yTickFormatter;
        private Double xRangeMin, xRangeMax, yRangeMin, yRangeMax;
        private int viewportSize = -1;
        private boolean showLegend = true;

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

        /**
         * Set the chart title, rendered centered above the plot area.
         */
        public Builder title(String title) {
            this.title = title;
            return this;
        }

        public Builder xLabel(String xLabel) {
            this.xLabel = xLabel;
            return this;
        }

        public Builder yLabel(String yLabel) {
            this.yLabel = yLabel;
            return this;
        }

        public Builder xScale(Scale scale) {
            this.xScale = scale;
            return this;
        }

        public Builder yScale(Scale scale) {
            this.yScale = scale;
            return this;
        }

        /**
         * Set a custom X-axis tick label formatter.
         * Maps numeric tick values to arbitrary label strings (#589).
         */
        public Builder xTickFormatter(Function<Double, String> formatter) {
            this.xTickFormatter = formatter;
            return this;
        }

        /**
         * Set a custom Y-axis tick label formatter.
         * Maps numeric tick values to arbitrary label strings (#589).
         */
        public Builder yTickFormatter(Function<Double, String> formatter) {
            this.yTickFormatter = formatter;
            return this;
        }

        /** Set explicit X-axis bounds, overriding auto-range (#590). */
        public Builder xRange(double min, double max) {
            this.xRangeMin = min;
            this.xRangeMax = max;
            return this;
        }

        /** Set explicit Y-axis bounds, overriding auto-range (#590). */
        public Builder yRange(double min, double max) {
            this.yRangeMin = min;
            this.yRangeMax = max;
            return this;
        }

        /** Set only the X-axis minimum, auto-range the maximum. */
        public Builder xMin(double min) {
            this.xRangeMin = min;
            return this;
        }

        /** Set only the X-axis maximum, auto-range the minimum. */
        public Builder xMax(double max) {
            this.xRangeMax = max;
            return this;
        }

        /** Set only the Y-axis minimum, auto-range the maximum. */
        public Builder yMin(double min) {
            this.yRangeMin = min;
            return this;
        }

        /** Set only the Y-axis maximum, auto-range the minimum. */
        public Builder yMax(double max) {
            this.yRangeMax = max;
            return this;
        }

        /**
         * Set the number of data points visible at a time.
         * When set, enables viewport scrolling via scrollLeft/scrollRight.
         * Default shows all data points (#594).
         */
        public Builder viewportSize(int size) {
            if (size == 0 || size < -1)
                throw new IllegalArgumentException(
                        "viewportSize must be positive or -1 (unset), got: " + size);
            this.viewportSize = size;
            return this;
        }

        public Builder showLegend(boolean show) {
            this.showLegend = show;
            return this;
        }

        public LineChart build() {
            return new LineChart(this);
        }
    }
}
