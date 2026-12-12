package com.garden.weather.client.debug.profiling;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.Locale;

/**
 * One measured code region. Accumulates call count, total and worst time
 * between reports. Main-thread only: begin/end/record are not synchronized;
 * work measured on another thread is handed over with {@link #record(long)}.
 */
@SideOnly(Side.CLIENT)
public final class TimingSection {

    private final String name;
    private final WeatherProfiler owner;
    private long startNs = -1L;
    private long totalNs;
    private long maxNs;
    private long lastNs;
    private int calls;

    TimingSection(WeatherProfiler owner, String name) {
        this.owner = owner;
        this.name = name;
    }

    public String name() {
        return name;
    }

    public void begin() {
        startNs = owner.isEnabled() ? System.nanoTime() : -1L;
    }

    public void end() {
        if (startNs < 0L) return;
        long elapsed = System.nanoTime() - startNs;
        startNs = -1L;
        record(elapsed);
    }

    /** Adds one measured duration; for timings taken elsewhere, e.g. on a worker thread. */
    public void record(long elapsed) {
        if (!owner.isEnabled()) return;
        lastNs = elapsed;
        totalNs += elapsed;
        if (elapsed > maxNs) maxNs = elapsed;
        calls++;
    }

    boolean hasSamples() {
        return calls > 0;
    }

    /** Duration of the most recent begin/end pair. */
    long lastNs() {
        return lastNs;
    }

    /** "name avg/max ms ×calls", then resets the window. */
    String drainReport(int ticks) {
        String line = String.format(Locale.ROOT, "%s avg=%.3fms max=%.3fms perTick=%.3fms calls=%d",
                name,
                totalNs / 1e6 / Math.max(1, calls),
                maxNs / 1e6,
                totalNs / 1e6 / Math.max(1, ticks),
                calls);
        reset();
        return line;
    }

    void reset() {
        startNs = -1L;
        totalNs = 0L;
        maxNs = 0L;
        lastNs = 0L;
        calls = 0;
    }
}
