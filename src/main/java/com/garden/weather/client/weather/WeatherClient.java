package com.garden.weather.client.weather;

import com.garden.weather.client.debug.profiling.WeatherProfiler;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.BiomeTraits;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Root of the client weather. Owns the subsystems and decides when they run;
 * knows nothing about what each of them does.
 */
@SideOnly(Side.CLIENT)
public final class WeatherClient {

    private final WeatherGate gate;
    private final List<WeatherSubsystem> subsystems;
    private final WeatherProfiler profiler;
    private final WorldView worldView;
    private final BiomeTraits traits;
    private volatile boolean resetRequested;
    private long tick;
    private boolean active;

    public WeatherClient(WeatherGate gate, List<WeatherSubsystem> subsystems, WeatherProfiler profiler,
            WorldView worldView, BiomeTraits traits) {
        this.gate = gate;
        this.subsystems = Collections.unmodifiableList(new ArrayList<WeatherSubsystem>(subsystems));
        this.profiler = profiler;
        this.worldView = worldView;
        this.traits = traits;
    }

    public void tick(Minecraft mc) {
        tick++;
        if (resetRequested) {
            resetRequested = false;
            resetAll();
        }
        if (mc.isGamePaused()) return;
        if (!gate.update(mc)) {
            deactivate();
            return;
        }
        active = true;
        TickContext ctx = new TickContext(mc.theWorld, mc.renderViewEntity, tick, worldView, traits);
        profiler.tick.begin();
        try {
            for (WeatherSubsystem subsystem : subsystems) {
                subsystem.tick(ctx);
            }
        } finally {
            profiler.tick.end();
            profiler.endTick();
        }
    }

    public boolean isActive() {
        return active;
    }

    /** Thread-safe: the reset itself runs at the start of the next tick. */
    public void requestReset() {
        resetRequested = true;
    }

    /** New connection: forget everything, including the gate state. Main thread only. */
    private void resetAll() {
        gate.reset();
        active = true; // force the reset below even if already inactive
        deactivate();
    }

    private void deactivate() {
        if (!active) return;
        active = false;
        for (WeatherSubsystem subsystem : subsystems) {
            subsystem.reset();
        }
    }
}
