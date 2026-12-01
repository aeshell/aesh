package org.aesh.charts.common;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * A named collection of (x, y) data points with color and style.
 * <p>
 * Stored in primitive arrays: boxed {@code List<Double>} storage costs
 * roughly six times the memory of a {@code double[]} pair, which dominates
 * the footprint of large series (#804). The {@link #xValues()} and
 * {@link #yValues()} views box lazily and are invalidated by later adds,
 * preserving the observable behavior of the previous unmodifiable live
 * view.
 */
public class DataSeries {

    private static final int INITIAL_CAPACITY = 16;

    private final String name;
    private double[] xValues;
    private double[] yValues;
    private int size;
    private String color; // ANSI color string
    private LineStyle lineStyle = LineStyle.SOLID;
    /** Lazily boxed views of the arrays, invalidated on add (#804). */
    private List<Double> xView;
    private List<Double> yView;

    public DataSeries(String name) {
        this.name = name;
        this.xValues = new double[INITIAL_CAPACITY];
        this.yValues = new double[INITIAL_CAPACITY];
    }

    public DataSeries(String name, double[] xValues, double[] yValues) {
        this(name);
        requireMatchingLengths(xValues.length, yValues.length);
        this.xValues = Arrays.copyOf(xValues, xValues.length);
        this.yValues = Arrays.copyOf(yValues, yValues.length);
        this.size = xValues.length;
    }

    public DataSeries(String name, List<Double> xValues, List<Double> yValues) {
        this(name);
        requireMatchingLengths(xValues.size(), yValues.size());
        ensureCapacity(xValues.size());
        for (int i = 0; i < xValues.size(); i++) {
            this.xValues[i] = xValues.get(i);
            this.yValues[i] = yValues.get(i);
        }
        this.size = xValues.size();
    }

    private static void requireMatchingLengths(int xSize, int ySize) {
        if (xSize != ySize)
            throw new IllegalArgumentException(
                    "x and y must have the same length, got: " + xSize + " and: " + ySize);
    }

    /**
     * Create a series from typed objects using accessor functions.
     */
    public static <T> DataSeries from(String name, List<T> data,
            java.util.function.ToDoubleFunction<T> xAccessor,
            java.util.function.ToDoubleFunction<T> yAccessor) {
        DataSeries series = new DataSeries(name);
        for (T item : data) {
            series.add(xAccessor.applyAsDouble(item), yAccessor.applyAsDouble(item));
        }
        return series;
    }

    /**
     * Create a series with sequential x-values (0, 1, 2, ...).
     */
    public static DataSeries ofValues(String name, double... values) {
        DataSeries series = new DataSeries(name);
        series.ensureCapacity(values.length);
        for (int i = 0; i < values.length; i++) {
            series.xValues[i] = i;
            series.yValues[i] = values[i];
        }
        series.size = values.length;
        return series;
    }

    private void ensureCapacity(int capacity) {
        if (capacity <= xValues.length)
            return;
        int newCapacity = Math.max(capacity, xValues.length * 2);
        xValues = Arrays.copyOf(xValues, newCapacity);
        yValues = Arrays.copyOf(yValues, newCapacity);
    }

    public void add(double x, double y) {
        ensureCapacity(size + 1);
        xValues[size] = x;
        yValues[size] = y;
        size++;
        xView = null;
        yView = null;
    }

    public String name() {
        return name;
    }

    public List<Double> xValues() {
        List<Double> view = xView;
        if (view == null) {
            view = box(xValues);
            xView = view;
        }
        return view;
    }

    public List<Double> yValues() {
        List<Double> view = yView;
        if (view == null) {
            view = box(yValues);
            yView = view;
        }
        return view;
    }

    private List<Double> box(double[] values) {
        List<Double> boxed = new ArrayList<>(size);
        for (int i = 0; i < size; i++)
            boxed.add(values[i]);
        return Collections.unmodifiableList(boxed);
    }

    public int size() {
        return size;
    }

    public double xAt(int index) {
        return xValues[index];
    }

    public double yAt(int index) {
        return yValues[index];
    }

    public double xMin() {
        double min = Double.POSITIVE_INFINITY;
        for (int i = 0; i < size; i++)
            if (Double.isFinite(xValues[i]))
                min = Math.min(min, xValues[i]);
        return Double.isFinite(min) ? min : 0;
    }

    public double xMax() {
        double max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < size; i++)
            if (Double.isFinite(xValues[i]))
                max = Math.max(max, xValues[i]);
        return Double.isFinite(max) ? max : 0;
    }

    public double yMin() {
        double min = Double.POSITIVE_INFINITY;
        for (int i = 0; i < size; i++)
            if (Double.isFinite(yValues[i]))
                min = Math.min(min, yValues[i]);
        return Double.isFinite(min) ? min : 0;
    }

    public double yMax() {
        double max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < size; i++)
            if (Double.isFinite(yValues[i]))
                max = Math.max(max, yValues[i]);
        return Double.isFinite(max) ? max : 0;
    }

    public String color() {
        return color;
    }

    public DataSeries color(String color) {
        this.color = color;
        return this;
    }

    public LineStyle lineStyle() {
        return lineStyle;
    }

    public DataSeries lineStyle(LineStyle lineStyle) {
        this.lineStyle = lineStyle;
        return this;
    }
}
