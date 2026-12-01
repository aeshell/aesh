package org.aesh.charts;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.aesh.charts.common.ChartStyle;
import org.aesh.charts.common.DataSeries;
import org.aesh.charts.common.LineStyle;
import org.aesh.charts.common.Marker;
import org.aesh.charts.common.Scale;
import org.aesh.charts.linechart.LineChart;
import org.junit.Test;

public class LineChartTest {

    @Test
    public void testBasicLineChart() {
        LineChart chart = LineChart.builder()
                .width(40).height(15)
                .style(ChartStyle.UNICODE)
                .yLabel("Value")
                .build();

        DataSeries series = DataSeries.ofValues("test", 1, 3, 5, 7, 5, 3, 1);
        chart.addSeries(series);

        String output = chart.render();
        assertNotNull(output);
        assertFalse(output.isEmpty());
    }

    @Test
    public void testBrailleLineChart() {
        LineChart chart = LineChart.builder()
                .width(40).height(12)
                .style(ChartStyle.BRAILLE)
                .build();

        DataSeries series = DataSeries.ofValues("sine", 0, 3, 5, 7, 5, 3, 0, -3, -5, -7, -5, -3, 0);
        chart.addSeries(series);

        String output = chart.render();
        assertNotNull(output);
        // Braille characters are in U+2800-U+28FF range
        boolean hasBraille = false;
        for (char c : output.toCharArray()) {
            if (c >= 0x2800 && c <= 0x28FF) {
                hasBraille = true;
                break;
            }
        }
        assertTrue("Should contain braille characters", hasBraille);
    }

    @Test
    public void testMultiSeriesChart() {
        LineChart chart = LineChart.builder()
                .width(50).height(15)
                .style(ChartStyle.UNICODE)
                .build();

        DataSeries s1 = DataSeries.ofValues("series1", 1, 2, 3, 4, 5);
        DataSeries s2 = DataSeries.ofValues("series2", 5, 4, 3, 2, 1);
        chart.addSeries(s1);
        chart.addSeries(s2);

        String output = chart.render();
        assertNotNull(output);
        // Legend should show both series names
        assertTrue("Should show series1 in legend", output.contains("series1"));
        assertTrue("Should show series2 in legend", output.contains("series2"));
    }

    @Test
    public void testDashedLine() {
        LineChart chart = LineChart.builder()
                .width(40).height(10)
                .style(ChartStyle.UNICODE)
                .showLegend(false)
                .build();

        DataSeries series = DataSeries.ofValues("dashed", 1, 2, 3, 4, 5);
        series.lineStyle(LineStyle.DASHED);
        chart.addSeries(series);

        String output = chart.render();
        assertNotNull(output);
    }

    @Test
    public void testEmptyChart() {
        LineChart chart = LineChart.builder().build();
        assertEquals("", chart.render());
    }

    @Test
    public void testFromAccessorFunction() {
        double[][] data = { { 0, 10 }, { 1, 20 }, { 2, 15 } };
        java.util.List<double[]> list = java.util.Arrays.asList(data);

        DataSeries series = DataSeries.from("points", list, d -> d[0], d -> d[1]);
        assertEquals(3, series.size());
        assertEquals(10.0, series.yAt(0), 0.001);
    }

    private static void assertEquals(String expected, String actual) {
        org.junit.Assert.assertEquals(expected, actual);
    }

    private static void assertEquals(int expected, int actual) {
        org.junit.Assert.assertEquals(expected, actual);
    }

    private static void assertEquals(double expected, double actual, double delta) {
        org.junit.Assert.assertEquals(expected, actual, delta);
    }

    @Test
    public void testTitleRendered() {
        DataSeries series = new DataSeries("data");
        for (int i = 0; i <= 10; i++) {
            series.add(i, i * 2);
        }

        LineChart chart = LineChart.builder()
                .title("My Chart Title")
                .width(40)
                .height(12)
                .build();
        chart.addSeries(series);

        String rendered = chart.render();
        assertTrue("Rendered output should contain the title",
                rendered.contains("My Chart Title"));
        // Title should be on the first line
        String firstLine = rendered.split("\n")[0];
        assertTrue("Title should be on the first line",
                firstLine.contains("My Chart Title"));
    }

    @Test
    public void testXTickFormatter() {
        String[] labels = { "Mon", "Tue", "Wed", "Thu", "Fri" };
        DataSeries series = new DataSeries("data");
        for (int i = 0; i < labels.length; i++) {
            series.add(i, (i + 1) * 10);
        }

        LineChart chart = LineChart.builder()
                .width(50)
                .height(10)
                .xTickFormatter(x -> {
                    int idx = (int) Math.round(x);
                    return idx >= 0 && idx < labels.length ? labels[idx] : "";
                })
                .build();
        chart.addSeries(series);

        String rendered = chart.render();
        assertTrue("Should contain custom X label 'Mon'", rendered.contains("Mon"));
        assertTrue("Should contain custom X label 'Fri'", rendered.contains("Fri"));
    }

    @Test
    public void testYTickFormatter() {
        DataSeries series = new DataSeries("data");
        series.add(0, 25);
        series.add(1, 75);

        LineChart chart = LineChart.builder()
                .width(40)
                .height(10)
                .yTickFormatter(y -> String.format("%.0f%%", y))
                .build();
        chart.addSeries(series);

        String rendered = chart.render();
        // Y-axis labels should have % suffix
        assertTrue("Should contain percentage format", rendered.contains("%"));
    }

    @Test
    public void testExplicitXRange() {
        DataSeries series = new DataSeries("data");
        for (int i = 0; i <= 10; i++) {
            series.add(i, i * 3);
        }

        LineChart chart = LineChart.builder()
                .width(40).height(10)
                .xRange(0, 10)
                .build();
        chart.addSeries(series);

        String rendered = chart.render();
        // X-axis should show 0 and 10 as bounds
        assertTrue("Should contain X min tick '0'", rendered.contains("0"));
        assertTrue("Should contain X max tick '10'", rendered.contains("10"));
        // Should NOT contain values beyond the explicit range
        assertFalse("Should not extend beyond 10", rendered.contains("12"));
    }

    @Test
    public void testExplicitYRange() {
        DataSeries series = new DataSeries("data");
        series.add(0, 35);
        series.add(5, 38);
        series.add(10, 32);

        LineChart chart = LineChart.builder()
                .width(40).height(10)
                .yRange(30, 40)
                .build();
        chart.addSeries(series);

        String rendered = chart.render();
        // Y-axis should show 30 and 40 as bounds
        assertTrue("Should contain Y min '30'",
                rendered.contains("30"));
        assertTrue("Should contain Y max '40'",
                rendered.contains("40"));
    }

    @Test
    public void testYMinAnchoredAtZero() {
        DataSeries series = new DataSeries("data");
        series.add(0, 50);
        series.add(1, 80);

        LineChart chart = LineChart.builder()
                .width(40).height(10)
                .yMin(0)
                .build();
        chart.addSeries(series);

        String rendered = chart.render();
        // Y-axis should start at 0
        assertTrue("Y-axis should include 0", rendered.contains("0"));
    }

    // --- Viewport tests (#594) ---

    @Test
    public void testViewportShowsSubsetOfData() {
        DataSeries series = new DataSeries("data");
        for (int i = 0; i < 20; i++) {
            series.add(i, i * 5);
        }

        // Show only 5 data points
        LineChart chart = LineChart.builder()
                .width(40).height(10)
                .viewportSize(5)
                .build();
        chart.addSeries(series);
        chart.scrollToStart();

        String rendered = chart.render();
        // X-axis should show range around 0-4 (first 5 points), not 0-19
        assertTrue("Should contain tick near 0", rendered.contains("0"));
        assertFalse("Should NOT contain tick at 19", rendered.contains("19."));
    }

    @Test
    public void testViewportViaBuilder() {
        DataSeries series = new DataSeries("data");
        for (int i = 0; i < 100; i++) {
            series.add(i, Math.sin(i * 0.1) * 10);
        }

        // Builder-set viewport should work
        LineChart chart = LineChart.builder()
                .width(50).height(10)
                .viewportSize(10)
                .build();
        chart.addSeries(series);

        // Default auto mode shows latest points (90-99)
        String rendered = chart.render();
        assertNotNull(rendered);
        assertFalse("Chart should not be empty", rendered.isEmpty());
    }

    @Test
    public void testScrollLeftShiftsWindow() {
        DataSeries series = new DataSeries("data");
        for (int i = 0; i < 20; i++) {
            series.add(i, i);
        }

        LineChart chart = LineChart.builder()
                .width(40).height(10)
                .viewportSize(5)
                .build();
        chart.addSeries(series);

        // Start at the end (auto mode: points 15-19)
        String renderedEnd = chart.render();

        // Scroll to start
        chart.scrollToStart();
        String renderedStart = chart.render();

        // The two renders should be different (different X range)
        assertFalse("Scrolled chart should differ from end-of-data chart",
                renderedEnd.equals(renderedStart));
    }

    @Test
    public void testScrollToEndShowsLatest() {
        DataSeries series = new DataSeries("data");
        for (int i = 0; i < 50; i++) {
            series.add(i, i * 2);
        }

        LineChart chart = LineChart.builder()
                .width(40).height(10)
                .viewportSize(10)
                .build();
        chart.addSeries(series);

        // scrollToEnd should show latest data
        chart.scrollToEnd();
        String rendered = chart.render();
        assertNotNull(rendered);
        // The last data point X value is 49, should be visible in the X-axis
        assertTrue("Should show data near the end",
                rendered.contains("49") || rendered.contains("48") || rendered.contains("50"));
    }

    @Test
    public void testViewportWindowUnitesDifferentLengths() {
        DataSeries a = new DataSeries("a");
        for (int i = 0; i < 10; i++)
            a.add(i, i);
        DataSeries b = new DataSeries("b");
        for (int i = 0; i < 4; i++)
            b.add(i, 100 + i);

        LineChart chart = LineChart.builder()
                .width(40).height(10)
                .viewportSize(5)
                .build();
        chart.addSeries(a);
        chart.addSeries(b);

        // Auto mode shows the last 5 index positions. Series b has only 4
        // points, all outside series a's window — each series contributes
        // its own latest points, so the Y range must still reach b (~100),
        // not just a's [5,9] slice.
        String rendered = chart.render();
        assertTrue("Short series values should be in Y range, got:\n" + rendered,
                rendered.contains("150"));
    }

    @Test
    public void testViewportWindowUnitesDifferentXOffsets() {
        DataSeries a = new DataSeries("a");
        for (int i = 0; i < 5; i++)
            a.add(i, i);
        DataSeries b = new DataSeries("b");
        for (int i = 0; i < 5; i++)
            b.add(100 + i, i);

        LineChart chart = LineChart.builder()
                .width(40).height(10)
                .viewportSize(3)
                .build();
        chart.addSeries(a);
        chart.addSeries(b);

        // Following series 0 only would show x in [2,4] and hide b entirely.
        // The union window must span both series' visible points.
        String rendered = chart.render();
        assertTrue("Offset series X range should be visible, got:\n" + rendered,
                rendered.contains("104"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testViewportSizeZeroRejected() {
        LineChart.builder().viewportSize(0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testViewportSizeNegativeRejected() {
        LineChart.builder().viewportSize(-5);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testWidthZeroRejected() {
        LineChart.builder().width(0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testHeightNegativeRejected() {
        LineChart.builder().height(-2);
    }

    @Test
    public void testViewportSizeUnsetAccepted() {
        LineChart chart = LineChart.builder().viewportSize(-1).build();
        assertNotNull(chart.render());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testScrollLeftNegativeRejected() {
        LineChart chart = LineChart.builder().build();
        chart.scrollLeft(-1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testScrollRightNegativeRejected() {
        LineChart chart = LineChart.builder().build();
        chart.scrollRight(-2);
    }

    @Test
    public void testNoViewportShowsAllData() {
        DataSeries series = new DataSeries("data");
        for (int i = 0; i < 20; i++) {
            series.add(i, i);
        }

        // No viewport set -- default behavior
        LineChart chart = LineChart.builder()
                .width(50).height(10)
                .build();
        chart.addSeries(series);

        String rendered = chart.render();
        // Should show full range including 0 and close to 20
        assertTrue("Should contain tick near 0", rendered.contains("0"));
    }

    @Test
    public void testNoTitleByDefault() {
        DataSeries series = new DataSeries("data");
        series.add(0, 0);
        series.add(1, 1);

        LineChart chart = LineChart.builder()
                .width(40)
                .height(10)
                .build();
        chart.addSeries(series);

        String rendered = chart.render();
        // Without a title, the first line should not be empty padding
        String firstLine = rendered.split("\n")[0];
        assertFalse("First line should not be blank without title",
                firstLine.trim().isEmpty());
    }

    /**
     * Regression test for #595: viewport clipping with braille style caused
     * ArrayIndexOutOfBoundsException in BrailleEncoder.dotBit() when data
     * points fell outside the visible X range.
     */
    @Test
    public void testBrailleViewportDoesNotThrow() {
        LineChart chart = LineChart.builder()
                .width(80).height(20)
                .style(ChartStyle.BRAILLE)
                .viewportSize(10)
                .build();

        DataSeries series = new DataSeries("test");
        for (int i = 0; i < 21; i++) {
            series.add(i, 35.0 + Math.random() * 0.1);
        }
        chart.addSeries(series);

        // Should not throw AIOOBE
        String output = chart.render();
        assertNotNull(output);
        assertFalse(output.isEmpty());

        // Should still contain braille characters in the visible area
        boolean hasBraille = false;
        for (char c : output.toCharArray()) {
            if (c >= 0x2800 && c <= 0x28FF) {
                hasBraille = true;
                break;
            }
        }
        assertTrue("Viewport braille chart should contain braille characters", hasBraille);
    }

    /**
     * Verify viewport clipping works with standard (non-braille) styles too.
     * plotStandard() had the same out-of-range issue but was masked by
     * Canvas.set() bounds checking.
     */
    @Test
    public void testStandardViewportSkipsOutOfRange() {
        LineChart chart = LineChart.builder()
                .width(60).height(15)
                .style(ChartStyle.UNICODE)
                .viewportSize(5)
                .build();

        DataSeries series = new DataSeries("test");
        for (int i = 0; i < 30; i++) {
            series.add(i, i * 2.0);
        }
        chart.addSeries(series);
        chart.scrollToStart();

        String output = chart.render();
        assertNotNull(output);
        assertFalse(output.isEmpty());
    }

    /**
     * Regression test for #596: viewport scrolling rendered braille data
     * left of the Y-axis, corrupting tick labels. Verify that the Y-axis
     * column area contains no braille characters after rendering.
     */
    @Test
    public void testBrailleViewportDoesNotBleedIntoYAxis() {
        // Use a Y-label to push the plot area rightward, creating a wide Y-axis zone
        LineChart chart = LineChart.builder()
                .width(80).height(20)
                .style(ChartStyle.BRAILLE)
                .yLabel("Value")
                .viewportSize(5)
                .build();

        DataSeries series = new DataSeries("test");
        for (int i = 0; i < 30; i++) {
            series.add(i, i * 3.0);
        }
        chart.addSeries(series);

        // Scroll to the middle so off-screen points exist on both sides
        chart.scrollToStart();
        chart.scrollRight(10);

        String output = chart.render();
        assertNotNull(output);

        // The Y-axis area is the leftmost columns. Braille characters
        // (U+2800-U+28FF) should only appear in the plot area, never
        // in the Y-axis label/tick columns.
        String[] lines = output.split("\n");
        // Y-axis width: find where the vertical axis bar is (first occurrence of the
        // box-drawing vertical character on a plot line)
        int yAxisEnd = -1;
        for (String line : lines) {
            int idx = line.indexOf('\u2502'); // │ box drawing vertical
            if (idx >= 0) {
                yAxisEnd = idx;
                break;
            }
        }
        // If no vertical bar found, the chart structure is different -- skip the check
        if (yAxisEnd > 0) {
            for (String line : lines) {
                String yAxisArea = line.substring(0, Math.min(yAxisEnd, line.length()));
                for (char c : yAxisArea.toCharArray()) {
                    assertFalse("Braille character U+" + Integer.toHexString(c)
                            + " found in Y-axis area: " + yAxisArea,
                            c >= 0x2800 && c <= 0x28FF);
                }
            }
        }
    }

    /**
     * Regression test for #597: viewport should show a consistent number
     * of data points regardless of scroll position. The X-axis range
     * must not widen due to autoRange nice-number rounding.
     */
    @Test
    public void testViewportConsistentPointCount() {
        LineChart chart = LineChart.builder()
                .width(80).height(15)
                .viewportSize(10)
                .xTickFormatter(x -> String.valueOf(x.intValue()))
                .build();

        DataSeries series = new DataSeries("data");
        for (int i = 0; i < 21; i++) {
            series.add(i, i * 2.0);
        }
        chart.addSeries(series);

        // Render at several scroll positions and verify the X-axis span
        // covers exactly viewportSize-1 = 9 units (10 points: start to start+9)
        chart.scrollToStart(); // position 0: points 0-9
        String r0 = chart.render();
        assertTrue("Position 0 should show tick '0'", r0.contains("0"));
        assertTrue("Position 0 should show tick '9'", r0.contains("9"));
        // Should NOT show tick values beyond the viewport
        assertFalse("Position 0 should not show '10'",
                containsTickLabel(r0, "10"));

        chart.scrollRight(5); // position 5: points 5-14
        String r5 = chart.render();
        assertTrue("Position 5 should show tick '5'", r5.contains("5"));

        // Render should change between positions (not stuck on same range)
        assertFalse("Scrolling should change the rendered output",
                r0.equals(r5));
    }

    // --- #802 ---

    @Test
    public void testLogChartRendersDecadeTicks() {
        LineChart chart = LineChart.builder().width(40).height(12)
                .style(ChartStyle.UNICODE).showLegend(false)
                .yScale(Scale.LOGARITHMIC).build();
        chart.addSeries(DataSeries.ofValues("log", 1, 10, 100));
        String output = chart.render();
        // Before #802 the linear autoRange rounded min to 0 and every tick
        // collapsed to the origin: no decade labels, empty plot
        assertTrue("decade tick labels must render, got: " + output,
                output.contains("100"));
    }

    @Test
    public void testColoredLegendNamesFitCanvasWidth() {
        // Colored legend entries must not spend canvas cells on ANSI escape
        // characters: three colored series keep all names visible (#802).
        LineChart chart = LineChart.builder().width(60).height(12)
                .style(ChartStyle.UNICODE)
                .build();
        DataSeries s1 = DataSeries.ofValues("2 cores", 1, 2, 3);
        DataSeries s2 = DataSeries.ofValues("4 cores", 3, 2, 1);
        DataSeries s3 = DataSeries.ofValues("8 cores", 2, 2, 2);
        s1.color("\u001B[31m");
        s2.color("\u001B[32m");
        s3.color("\u001B[33m");
        chart.addSeries(s1);
        chart.addSeries(s2);
        chart.addSeries(s3);
        String output = chart.render();
        String plain = output.replaceAll("\u001B\\[[;\\d]*m", "");
        assertTrue("legend name clipped: " + plain, plain.contains("2 cores"));
        assertTrue("legend name clipped: " + plain, plain.contains("4 cores"));
        assertTrue("legend name clipped: " + plain, plain.contains("8 cores"));
        // Colors are preserved as cell styles, re-emitted on render
        assertTrue("colors must survive rendering", output.contains("\u001B[31m"));
        assertTrue("colors must survive rendering", output.contains("\u001B[33m"));
    }

    @Test
    public void testBrailleReachesBottomPlotRow() {
        // The braille sub-cell grid must cover the bottom plot row: the
        // data minimum renders there, aligned with the Y-axis min tick (#802).
        LineChart chart = LineChart.builder().width(40).height(12)
                .style(ChartStyle.BRAILLE).showLegend(false).build();
        chart.addSeries(DataSeries.ofValues("s", 0, 5, 10));
        String output = chart.render();
        String[] lines = output.split("\n", -1);
        int axisRow = -1;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].indexOf('\u2534') >= 0) { // ┴ bottom axis tick row
                axisRow = i;
                break;
            }
        }
        assertTrue("axis row not found", axisRow > 0);
        String bottomRow = lines[axisRow - 1];
        assertTrue("bottom plot row must contain braille dots: <" + bottomRow + ">",
                containsBraille(bottomRow));
    }

    // --- #803 ---

    @Test
    public void testEmptySeriesDoesNotPoisonBounds() {
        // An empty series used to drag the Y range to 0 via its min/max
        // fallbacks; only real data may contribute bounds
        LineChart chart = LineChart.builder().width(40).height(10)
                .style(ChartStyle.UNICODE).showLegend(false).build();
        chart.addSeries(DataSeries.ofValues("real", 100, 125, 150, 175, 200));
        chart.addSeries(new DataSeries("empty"));
        String output = chart.render();
        // Range 100-200 ticks at 100/125/150/175/200; the poisoned range
        // 0-200 would tick at 0/50/100/150/200 with no 125
        assertTrue("narrow range tick expected: " + output, output.contains("125"));
    }

    @Test
    public void testEmptySeriesOnlyStillRenders() {
        LineChart chart = LineChart.builder().width(30).height(8)
                .style(ChartStyle.UNICODE).showLegend(false).build();
        chart.addSeries(new DataSeries("empty"));
        String output = chart.render();
        assertFalse(output.isEmpty());
    }

    @Test
    public void testNonFiniteValuesAreSkipped() {
        // NaN/Infinity used to poison the bounds (NaN tick labels) and wrap
        // to the left edge through (int) NaN
        LineChart chart = LineChart.builder().width(40).height(10)
                .style(ChartStyle.UNICODE).showLegend(false).build();
        DataSeries dirty = new DataSeries("dirty");
        dirty.add(0, 10);
        dirty.add(1, Double.NaN);
        dirty.add(2, 30);
        dirty.add(3, Double.POSITIVE_INFINITY);
        dirty.add(4, 20);
        chart.addSeries(dirty);
        String output = chart.render();
        assertFalse("NaN must not appear in tick labels: " + output,
                output.contains("NaN"));
        assertFalse("Infinity must not appear in tick labels: " + output,
                output.contains("Infinity"));
        // The finite points still render
        assertTrue(output.contains("\u2022"));
    }

    @Test
    public void testMarkerLabelWiderThanPlotStaysInside() {
        // A label wider than the plot used to start left of plotLeft and
        // overwrite the Y-axis
        LineChart chart = LineChart.builder().width(24).height(10)
                .style(ChartStyle.UNICODE).showLegend(false).build();
        chart.addSeries(DataSeries.ofValues("s", 1, 5, 3));
        chart.addMarker(Marker.at(1, 5).label("a-very-long-marker-label"));
        String[] lines = chart.render().split("\n", -1);
        for (String line : lines) {
            int idx = line.indexOf("a-very-long");
            assertTrue("marker label must not start at column 0: <" + line + ">",
                    idx != 0);
        }
    }

    @Test
    public void testMarkerSymbolsSurviveLabels() {
        // Labels are placed after all symbols, avoiding symbol cells
        LineChart chart = LineChart.builder().width(40).height(10)
                .style(ChartStyle.UNICODE).showLegend(false).build();
        chart.addSeries(DataSeries.ofValues("s", 1, 2, 3, 4, 5));
        chart.addMarker(Marker.at(1, 2).label("aaaaaaaaaa").symbol('A'));
        chart.addMarker(Marker.at(1, 1.5).label("bbbbbbbbbb").symbol('B'));
        chart.addMarker(Marker.at(2, 3).label("cccccccccc").symbol('C'));
        String output = chart.render();
        assertTrue("symbol A must survive: " + output, output.contains("A"));
        assertTrue("symbol B must survive: " + output, output.contains("B"));
        assertTrue("symbol C must survive: " + output, output.contains("C"));
    }

    private static boolean containsBraille(String line) {
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c >= 0x2800 && c <= 0x28FF)
                return true;
        }
        return false;
    }

    /**
     * Check if a rendered chart output contains a specific tick label
     * on the X-axis (bottom lines). Avoids false positives from Y-axis
     * labels by only checking the last 3 lines.
     */
    private static boolean containsTickLabel(String rendered, String label) {
        String[] lines = rendered.split("\n");
        // X-axis labels are in the last 2-3 lines
        for (int i = Math.max(0, lines.length - 3); i < lines.length; i++) {
            // Check for the label as a standalone token (surrounded by spaces or at edges)
            String line = lines[i];
            int idx = line.indexOf(label);
            while (idx >= 0) {
                boolean leftOk = idx == 0 || !Character.isDigit(line.charAt(idx - 1));
                int end = idx + label.length();
                boolean rightOk = end >= line.length() || !Character.isDigit(line.charAt(end));
                if (leftOk && rightOk)
                    return true;
                idx = line.indexOf(label, idx + 1);
            }
        }
        return false;
    }
}
