package com.garden.weather.client.weather.glass;

import com.garden.weather.client.render.GlassFrostTextures;
import com.garden.weather.core.hooks.GlassFaceHooks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Publishes immutable batches to the terrain mesh builders and staggers chunk rebuilds. */
public final class GlassMeshFrost {
    private static volatile Map<Long, Map<Integer, Integer>> published = Collections.emptyMap();
    private final ArrayDeque<Long> dirty = new ArrayDeque<>();
    private Map<Long, Map<Integer, Integer>> desired = Collections.emptyMap();
    private List<GlassSurface> samples = Collections.emptyList();
    private Map<Long, Map<Integer, Integer>> sampling;
    private int sampleCursor;
    private long nextSample;

    void clear() {
        published = Collections.emptyMap();
        desired = Collections.emptyMap();
        dirty.clear();
        samples = Collections.emptyList();
        sampling = null;
        sampleCursor = 0;
        nextSample = 0;
    }

    void tick(WorldClient world, long tick, GlassWeather weather, List<GlassSurface> surfaces) {
        if (sampling == null && tick >= nextSample) {
            beginSampling(surfaces);
        }
        if (sampling != null) {
            long deadline = System.nanoTime() + 500_000L;
            while (sampleCursor < samples.size() && System.nanoTime() < deadline) {
                sample(world, weather, samples.get(sampleCursor++));
            }
            if (sampleCursor == samples.size()) {
                Set<Long> keys = new HashSet<>(sampling.keySet());
                keys.addAll(published.keySet());
                dirty.clear();
                for (long key : keys) {
                    if (!sampling.getOrDefault(key, Collections.emptyMap())
                            .equals(published.getOrDefault(key, Collections.emptyMap()))) dirty.add(key);
                }
                desired = sampling;
                sampling = null;
                samples = Collections.emptyList();
                nextSample = tick + 10;
            }
        }

        if (dirty.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld != world || mc.renderGlobal == null) return;
        Map<Long, Map<Integer, Integer>> update = new HashMap<>(published);
        long[] changed = new long[Math.min(2, dirty.size())];
        for (int i = 0; i < changed.length; i++) {
            long key = dirty.remove();
            changed[i] = key;
            Map<Integer, Integer> chunk = desired.get(key);
            if (chunk == null) update.remove(key);
            else update.put(key, chunk);
        }
        published = update;
        for (long key : changed) {
            int x = (int) (key >> 34) << 4;
            int y = ((int) key & 255) << 4;
            int z = (int) (key << 26 >> 34) << 4;
            mc.renderGlobal.markBlockRangeForRenderUpdate(x, y, z, x + 15, y + 15, z + 15);
        }
    }

    private void beginSampling(List<GlassSurface> surfaces) {
        sampling = new HashMap<>();
        samples = new ArrayList<>(surfaces);
        sampleCursor = 0;
    }

    private void sample(WorldClient world, GlassWeather weather, GlassSurface surface) {
        if (surface.solid || (!GlassFaceHooks.supports(surface.block) && !GlassFaceHooks.supportsPane(surface.block))
                || world.getBlock(surface.x, surface.y, surface.z) != surface.block) return;
        int meta = world.getBlockMetadata(surface.x, surface.y, surface.z);
        int faces = 0;
        for (GlassSurface.Face face : surface.faces) {
            if (!face.visible || face.frostRim == 0 || weather.rainingOn(face)
                    || !GlassFrostTextures.supports(
                            GlassFrostTextures.baseIcon(surface.block, face.side.ordinal(), meta))) continue;
            float frost = face.frost * (face.horizontal() ? face.outside * 0.65f : 0.90f + 0.10f * face.outside);
            if (frost < 0.10f) continue;
            int variant = face.frostRim | (frost >= 0.66f ? 16 : 0);
            if (face.side.offsetZ < 0 || face.side.offsetX > 0) {
                variant = (variant & ~3) | ((variant & 1) << 1) | ((variant & 2) >> 1);
            }
            if (face.horizontal()) {
                variant = (variant & ~12) | ((variant & 4) << 1) | ((variant & 8) >> 1);
            }
            faces |= variant << (face.side.ordinal() * 5);
        }
        if (faces != 0) {
            sampling.computeIfAbsent(sectionKey(surface.x, surface.y, surface.z), key -> new HashMap<>())
                    .put(localKey(surface.x, surface.y, surface.z), faces);
        }
    }

    public static int facesAt(int x, int y, int z) {
        Map<Integer, Integer> chunk = published.get(sectionKey(x, y, z));
        return chunk == null ? 0 : chunk.getOrDefault(localKey(x, y, z), 0);
    }

    private static long sectionKey(int x, int y, int z) {
        return GlassWeather.key(x >> 4, y >> 4, z >> 4);
    }

    private static int localKey(int x, int y, int z) {
        return ((y & 15) << 8) | ((z & 15) << 4) | (x & 15);
    }
}
