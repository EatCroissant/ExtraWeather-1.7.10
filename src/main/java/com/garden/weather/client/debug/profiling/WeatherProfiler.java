package com.garden.weather.client.debug.profiling;

import com.garden.weather.config.WeatherSettings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Main-thread cost of the weather mod. Enabled by {@code debugLogging} in the
 * config or at runtime with {@code /particlerain profile on}. Every
 * {@link #REPORT_TICKS} client ticks it logs per-section averages/maxima and
 * how many ticks exceeded the {@link #BUDGET_NS} budget.
 *
 * Purpose: decide with numbers whether the simulation must move to a worker
 * thread (see the architecture plan), instead of guessing.
 */
@SideOnly(Side.CLIENT)
public final class WeatherProfiler {

    private static final Logger LOG = LogManager.getLogger("ExtraWeather/Profiler");
    private static final int REPORT_TICKS = 200;
    private static final long BUDGET_NS = 2_000_000L;

    private final WeatherSettings settings;
    private final List<TimingSection> sections = new ArrayList<TimingSection>();

    // Whole client tick of the mod; subsystems add "tick.<name>" sections.
    public final TimingSection tick = section("tick.total");
    // Per frame.
    public final TimingSection render = section("frame.render");
    public final TimingSection fog = section("frame.fog");

    private Boolean override;
    private int ticks;
    private int overBudgetTicks;
    private long worstTickNs;
    private String lastReport = "no data yet";

    public WeatherProfiler(WeatherSettings settings) {
        this.settings = settings;
    }

    /** Section with this name, created on first use; report order = creation order. */
    public TimingSection section(String name) {
        for (TimingSection existing : sections) {
            if (existing.name().equals(name)) return existing;
        }
        TimingSection s = new TimingSection(this, name);
        sections.add(s);
        return s;
    }

    public boolean isEnabled() {
        return override != null ? override.booleanValue() : settings.debugLogging();
    }

    /** Runtime switch for this session; {@code null} returns control to the config. */
    public void setOverride(Boolean value) {
        override = value;
        resetWindow();
    }

    public String lastReport() {
        return lastReport;
    }

    public List<TimingSection> sections() {
        return Collections.unmodifiableList(sections);
    }

    /** Call once per client tick after {@link #tick} ended. */
    public void endTick() {
        if (!isEnabled()) return;
        long tickNs = tick.lastNs();
        if (tickNs > BUDGET_NS) overBudgetTicks++;
        if (tickNs > worstTickNs) worstTickNs = tickNs;
        if (++ticks < REPORT_TICKS) return;
        report();
    }

    private void report() {
        StringBuilder out = new StringBuilder(512);
        out.append(String.format(Locale.ROOT,
                "window=%d ticks, over %.1fms: %d, worst tick %.3fms",
                ticks, BUDGET_NS / 1e6, overBudgetTicks, worstTickNs / 1e6));
        for (TimingSection s : sections) {
            if (!s.hasSamples()) continue;
            out.append("\n  ").append(s.drainReport(ticks));
        }
        lastReport = out.toString();
        LOG.info(lastReport);
        resetCounters();
    }

    private void resetWindow() {
        for (TimingSection s : sections) s.reset();
        resetCounters();
    }

    private void resetCounters() {
        ticks = 0;
        overBudgetTicks = 0;
        worstTickNs = 0L;
    }
}
