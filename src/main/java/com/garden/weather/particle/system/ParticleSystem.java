package com.garden.weather.particle.system;

import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.client.wind.WindField;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.ParticleSink;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Owns the live weather particles: admission with per-kind budgets, the
 * step, removal and the counters.
 *
 * The step runs on the {@link ParticleWorker}. Every public method called
 * from any other thread first awaits the running step, so the main thread
 * never sees particles mid-step; particles spawning children inside the step
 * run on the worker and do not wait.
 */
@SideOnly(Side.CLIENT)
public final class ParticleSystem implements ParticleSink {

    /** The dense-region culler runs every this many ticks. */
    private static final int DENSE_CULL_INTERVAL = 2;

    private final List<Particle> live = new ArrayList<Particle>();
    /** Spawned while ticking (rain -> ripples, splashes); merged before the next tick. */
    private final List<Particle> pending = new ArrayList<Particle>();
    private final int[] counts = new int[ParticleKind.values().length];
    private final DenseRegionCuller culler;
    private final ParticleWorker worker;
    private final WeatherSettings settings;
    private boolean ticking;
    private int nextId;
    private int cullTimer;
    private int spawnedSinceSummary;

    public ParticleSystem(ParticleWorker worker, WeatherSettings settings, ClientCamera camera, WindField wind) {
        this.worker = worker;
        this.settings = settings;
        this.culler = new DenseRegionCuller(settings, camera, wind);
    }

    // --- ParticleSink ---------------------------------------------------------

    @Override
    public void add(Particle particle) {
        sync();
        if (particle.isDead()) return;
        particle.assignId(nextId++);
        counts[particle.kind().ordinal()]++;
        spawnedSinceSummary++;
        (ticking ? pending : live).add(particle);
    }

    @Override
    public int count(ParticleKind kind) {
        sync();
        return counts[kind.ordinal()];
    }

    @Override
    public boolean canSpawn(ParticleKind kind) {
        return count(kind) < settings.maxParticleAmount();
    }

    // --- lifecycle ------------------------------------------------------------

    /** Starts the next step; it runs while the main thread renders the world. */
    public void launchStep() {
        worker.launch(this::step);
    }

    /** Waits for the running step, if any. */
    public void awaitStep() {
        worker.await();
    }

    private void step() {
        mergePending();
        ticking = true;
        try {
            for (int i = 0, n = live.size(); i < n; i++) {
                Particle particle = live.get(i);
                particle.update();
                if (!particle.isDead() && particle.shouldCullAfterFade()) particle.kill();
            }
        } finally {
            ticking = false;
        }
        if (++cullTimer >= DENSE_CULL_INTERVAL) {
            cullTimer = 0;
            culler.cull(live);
        }
        removeDead();
    }

    public void clear() {
        sync();
        mergePending();
        // Killed, not just dropped: emitters that keep references (ground
        // fog spacing) must see cleared particles as gone.
        for (Particle particle : live) {
            particle.kill();
            removed(particle);
        }
        live.clear();
    }

    @Override
    public int size() {
        sync();
        return live.size() + pending.size();
    }

    /** Live particles in insertion order, for the renderer. */
    List<Particle> live() {
        sync();
        return live;
    }

    private void sync() {
        if (!worker.isWorkerThread()) worker.await();
    }

    private void mergePending() {
        if (pending.isEmpty()) return;
        live.addAll(pending);
        pending.clear();
    }

    /** In-place compaction: one pass, no per-element shifting. */
    private void removeDead() {
        int write = 0;
        for (int read = 0, n = live.size(); read < n; read++) {
            Particle particle = live.get(read);
            if (particle.isDead()) removed(particle);
            else live.set(write++, particle);
        }
        for (int i = live.size() - 1; i >= write; i--) live.remove(i);
    }

    private void removed(Particle particle) {
        counts[particle.kind().ordinal()]--;
        particle.onRemoved();
    }

    // --- diagnostics ----------------------------------------------------------

    /** Counts by kind and class, plus spawns since the previous summary. */
    public String summary() {
        sync();
        Map<String, Integer> types = new LinkedHashMap<String, Integer>();
        for (Particle particle : live) {
            String name = particle.getClass().getSimpleName();
            Integer previous = types.get(name);
            types.put(name, previous == null ? 1 : previous + 1);
        }
        StringBuilder kinds = new StringBuilder();
        for (ParticleKind kind : ParticleKind.values()) {
            kinds.append(kind.name().toLowerCase(Locale.ROOT)).append('=').append(count(kind)).append(' ');
        }
        int spawned = spawnedSinceSummary;
        spawnedSinceSummary = 0;
        return "alive=" + size() + " spawned=" + spawned + " " + kinds + "types=" + types
                + " sectors=" + culler.describeSectors(live);
    }

    /** Paths of the first {@code limit} live particles. */
    public String pathSample(int limit) {
        sync();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < live.size() && i < limit; i++) {
            out.append(' ').append(live.get(i).describePath());
        }
        return out.toString();
    }
}
