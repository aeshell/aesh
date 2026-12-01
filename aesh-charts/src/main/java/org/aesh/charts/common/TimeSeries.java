package org.aesh.charts.common;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * A time-indexed data series where the X-axis represents timestamps.
 * <p>
 * Stored in primitive arrays ({@code long[]} + {@code double[]}); the
 * {@link #timestamps()} and {@link #values()} views box lazily and are
 * invalidated by later adds (#804).
 */
public class TimeSeries {

    private static final int INITIAL_CAPACITY = 16;

    private final String name;
    private long[] timestamps; // epoch millis
    private double[] values;
    private int size;
    private String color;
    private LineStyle lineStyle = LineStyle.SOLID;
    /** Lazily boxed views of the arrays, invalidated on add (#804). */
    private List<Long> timestampView;
    private List<Double> valueView;

    public TimeSeries(String name) {
        this.name = name;
        this.timestamps = new long[INITIAL_CAPACITY];
        this.values = new double[INITIAL_CAPACITY];
    }

    /**
     * Create from arrays.
     */
    public static TimeSeries of(String name, long[] timestamps, double[] values) {
        TimeSeries ts = new TimeSeries(name);
        requireMatchingLengths(timestamps.length, values.length);
        ts.timestamps = Arrays.copyOf(timestamps, timestamps.length);
        ts.values = Arrays.copyOf(values, values.length);
        ts.size = timestamps.length;
        return ts;
    }

    /**
     * Create from Instant list.
     */
    public static TimeSeries of(String name, List<Instant> timestamps, List<Double> values) {
        TimeSeries ts = new TimeSeries(name);
        requireMatchingLengths(timestamps.size(), values.size());
        ts.ensureCapacity(timestamps.size());
        for (int i = 0; i < timestamps.size(); i++) {
            ts.timestamps[i] = timestamps.get(i).toEpochMilli();
            ts.values[i] = values.get(i);
        }
        ts.size = timestamps.size();
        return ts;
    }

    private static void requireMatchingLengths(int xSize, int ySize) {
        if (xSize != ySize)
            throw new IllegalArgumentException(
                    "timestamps and values must have the same length, got: " + xSize + " and: " + ySize);
    }

    /**
     * Create from typed objects using accessor functions.
     */
    public static <T> TimeSeries from(String name, List<T> data,
            java.util.function.ToLongFunction<T> timestampAccessor,
            java.util.function.ToDoubleFunction<T> valueAccessor) {
        TimeSeries ts = new TimeSeries(name);
        for (T item : data) {
            ts.add(timestampAccessor.applyAsLong(item), valueAccessor.applyAsDouble(item));
        }
        return ts;
    }

    private void ensureCapacity(int capacity) {
        if (capacity <= timestamps.length)
            return;
        int newCapacity = Math.max(capacity, timestamps.length * 2);
        timestamps = Arrays.copyOf(timestamps, newCapacity);
        values = Arrays.copyOf(values, newCapacity);
    }

    public void add(long epochMillis, double value) {
        ensureCapacity(size + 1);
        timestamps[size] = epochMillis;
        values[size] = value;
        size++;
        timestampView = null;
        valueView = null;
    }

    public void addInstant(Instant time, double value) {
        add(time.toEpochMilli(), value);
    }

    public String name() {
        return name;
    }

    public int size() {
        return size;
    }

    public long timestampAt(int index) {
        return timestamps[index];
    }

    public double valueAt(int index) {
        return values[index];
    }

    public List<Long> timestamps() {
        List<Long> view = timestampView;
        if (view == null) {
            List<Long> boxed = new ArrayList<>(size);
            for (int i = 0; i < size; i++)
                boxed.add(timestamps[i]);
            view = Collections.unmodifiableList(boxed);
            timestampView = view;
        }
        return view;
    }

    public List<Double> values() {
        List<Double> view = valueView;
        if (view == null) {
            List<Double> boxed = new ArrayList<>(size);
            for (int i = 0; i < size; i++)
                boxed.add(values[i]);
            view = Collections.unmodifiableList(boxed);
            valueView = view;
        }
        return view;
    }

    public long startTime() {
        return size == 0 ? 0 : timestamps[0];
    }

    public long endTime() {
        return size == 0 ? 0 : timestamps[size - 1];
    }

    public double minValue() {
        double min = Double.POSITIVE_INFINITY;
        for (int i = 0; i < size; i++)
            if (Double.isFinite(values[i]))
                min = Math.min(min, values[i]);
        return Double.isFinite(min) ? min : 0;
    }

    public double maxValue() {
        double max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < size; i++)
            if (Double.isFinite(values[i]))
                max = Math.max(max, values[i]);
        return Double.isFinite(max) ? max : 0;
    }

    /**
     * Convert to a DataSeries where X = epoch millis as doubles.
     */
    public DataSeries toDataSeries() {
        double[] xs = new double[size];
        for (int i = 0; i < size; i++)
            xs[i] = timestamps[i];
        double[] ys = values.length == size ? values : Arrays.copyOf(values, size);
        DataSeries ds = new DataSeries(name, xs, ys);
        ds.color(color);
        ds.lineStyle(lineStyle);
        return ds;
    }

    public String color() {
        return color;
    }

    public TimeSeries color(String color) {
        this.color = color;
        return this;
    }

    public LineStyle lineStyle() {
        return lineStyle;
    }

    public TimeSeries lineStyle(LineStyle lineStyle) {
        this.lineStyle = lineStyle;
        return this;
    }
}
