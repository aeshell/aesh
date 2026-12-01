package org.aesh.charts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.aesh.charts.barchart.BarChart;
import org.aesh.charts.barchart.Orientation;
import org.aesh.charts.common.ChartStyle;
import org.junit.Test;

public class BarChartTest {

    @Test
    public void testVerticalBarChart() {
        BarChart chart = BarChart.builder()
                .width(40).height(15)
                .orientation(Orientation.VERTICAL)
                .style(ChartStyle.UNICODE)
                .build();
        chart.addBar("Q1", 42.5);
        chart.addBar("Q2", 38.1);
        chart.addBar("Q3", 55.2);
        String output = chart.render();
        assertNotNull(output);
        assertTrue("Should contain Q1 label", output.contains("Q1"));
        assertTrue("Should contain Q2 label", output.contains("Q2"));
        assertTrue("Should contain Q3 label", output.contains("Q3"));
    }

    @Test
    public void testHorizontalBarChart() {
        BarChart chart = BarChart.builder()
                .width(40).height(5)
                .orientation(Orientation.HORIZONTAL)
                .style(ChartStyle.UNICODE)
                .build();
        chart.addBar("CPU", 78.5);
        chart.addBar("MEM", 45.2);
        chart.addBar("DSK", 92.1);
        String output = chart.render();
        assertNotNull(output);
        assertTrue("Should contain CPU label", output.contains("CPU"));
        assertTrue("Should contain MEM label", output.contains("MEM"));
    }

    @Test
    public void testAsciiStyle() {
        BarChart chart = BarChart.builder()
                .width(30).height(10)
                .style(ChartStyle.ASCII)
                .build();
        chart.addBar("A", 10);
        chart.addBar("B", 20);
        String output = chart.render();
        assertNotNull(output);
        assertTrue("ASCII style should use # for bars", output.contains("#"));
    }

    @Test
    public void testEmptyBarChart() {
        BarChart chart = BarChart.builder().build();
        assertEquals("", chart.render());
    }

    @Test
    public void testSingleBar() {
        BarChart chart = BarChart.builder()
                .width(20).height(10)
                .build();
        chart.addBar("Only", 100);
        String output = chart.render();
        assertNotNull(output);
        assertTrue("Should contain the label", output.contains("Only"));
    }

    @Test
    public void testAllNegativeValues() {
        BarChart chart = BarChart.builder()
                .width(40).height(10)
                .orientation(Orientation.VERTICAL)
                .style(ChartStyle.UNICODE)
                .build();
        chart.addBar("a", -5);
        chart.addBar("b", -1);
        String output = chart.render();
        assertNotNull(output);
        // Largest (least negative) bar should render cells, smallest none —
        // and value labels must show
        assertTrue(output.contains("-5"));
        assertTrue(output.contains("-1"));
        assertTrue(output.contains("\u2588"));
    }

    @Test
    public void testAllNegativeHorizontal() {
        BarChart chart = BarChart.builder()
                .width(40).height(5)
                .orientation(Orientation.HORIZONTAL)
                .style(ChartStyle.UNICODE)
                .build();
        chart.addBar("a", -5);
        chart.addBar("b", -1);
        String output = chart.render();
        assertTrue(output.contains("a"));
        assertTrue(output.contains("b"));
        assertTrue(output.contains("-5"));
        assertTrue(output.contains("\u2588"));
    }

    @Test
    public void testAllZeroValues() {
        BarChart chart = BarChart.builder()
                .width(40).height(10)
                .orientation(Orientation.VERTICAL)
                .style(ChartStyle.UNICODE)
                .build();
        chart.addBar("a", 0);
        chart.addBar("b", 0);
        String output = chart.render();
        assertNotNull(output);
        assertTrue(output.contains("a"));
    }

    @Test
    public void testFullWidthBarKeepsValue() {
        BarChart chart = BarChart.builder()
                .width(20).height(5)
                .orientation(Orientation.HORIZONTAL)
                .style(ChartStyle.UNICODE)
                .build();
        chart.addBar("max", 100);
        String output = chart.render();
        assertTrue("Value must survive full-width bar, got:\n" + output,
                output.contains("100"));
    }

    @Test
    public void testFullHeightBarKeepsValue() {
        BarChart chart = BarChart.builder()
                .width(30).height(6)
                .orientation(Orientation.VERTICAL)
                .style(ChartStyle.UNICODE)
                .build();
        chart.addBar("tall", 100);
        chart.addBar("tiny", 1);
        String output = chart.render();
        assertTrue("Value must survive full-height bar, got:\n" + output,
                output.contains("100"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testWidthZeroRejected() {
        BarChart.builder().width(0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testHeightNegativeRejected() {
        BarChart.builder().height(-1);
    }

    // --- #803 ---

    @Test
    public void testVerticalCornerRenders() {
        // The horizontal axis line used to start on the corner cell and
        // overwrite the └ glyph
        BarChart chart = BarChart.builder().width(30).height(10)
                .orientation(Orientation.VERTICAL).style(ChartStyle.UNICODE).build();
        chart.addBar("a", 5);
        assertTrue("corner glyph must render, got:\n" + chart.render(),
                chart.render().contains("\u2514"));
    }

    @Test
    public void testAllNegativeAxisShowsRangeNotZero() {
        // All-non-positive data scales within [min, max]: the bottom axis
        // label is the minimum, not a bogus 0
        BarChart chart = BarChart.builder().width(40).height(10)
                .orientation(Orientation.VERTICAL).style(ChartStyle.UNICODE).build();
        chart.addBar("a", -5);
        chart.addBar("b", -1);
        String output = chart.render();
        assertTrue(output.contains("-5"));
        assertTrue(output.contains("-1"));
        assertFalse("a zero baseline label must not appear for all-negative data: "
                + output, output.contains("0"));
    }

    @Test
    public void testMixedSignValueLabelStaysAboveAxis() {
        // A negative value on a zero baseline renders no bar; its value
        // label must stay in the plot area instead of dropping below the axis
        BarChart chart = BarChart.builder().width(40).height(10)
                .orientation(Orientation.VERTICAL).style(ChartStyle.UNICODE).build();
        chart.addBar("pos", 8);
        chart.addBar("neg", -4);
        String[] lines = chart.render().split("\n", -1);
        int axisRow = -1;
        int labelRow = -1;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].indexOf('\u2514') >= 0)
                axisRow = i;
            if (lines[i].contains("-4"))
                labelRow = i;
        }
        assertTrue("axis row found", axisRow >= 0);
        assertTrue("value label found", labelRow >= 0);
        assertTrue("negative value label must sit above the axis, got line "
                + labelRow + " vs axis " + axisRow, labelRow < axisRow);
    }

    @Test
    public void testEmptyLabelsDoNotCrashHorizontal() {
        // All-empty labels used to produce "%0s" and throw
        BarChart chart = BarChart.builder().width(20).height(3)
                .orientation(Orientation.HORIZONTAL).style(ChartStyle.UNICODE).build();
        chart.addBar("", 5);
        chart.addBar("", 3);
        String output = chart.render();
        assertFalse(output.isEmpty());
    }

    @Test
    public void testShortHeightStillRenders() {
        // height 2 used to give plotHeight 0; now clamped so the axis and
        // bars still draw (bar labels clip away gracefully)
        BarChart chart = BarChart.builder().width(30).height(2)
                .orientation(Orientation.VERTICAL).style(ChartStyle.UNICODE).build();
        chart.addBar("x", 5);
        chart.addBar("y", 9);
        String output = chart.render();
        assertTrue(output.contains("\u2588"));
    }

    private static void assertEquals(String expected, String actual) {
        org.junit.Assert.assertEquals(expected, actual);
    }
}
