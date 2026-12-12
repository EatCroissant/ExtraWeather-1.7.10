package com.garden.weather.particle;

import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.client.debug.ParticleTraceDatabase;
import com.garden.weather.client.wind.WindField;
import com.garden.weather.client.world.ChunkPresence;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.render.WeatherSprites;
import com.garden.weather.particle.tint.WaterTint;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.client.multiplayer.WorldClient;

import java.util.Random;

/**
 * Everything a particle may read: the weather snapshot, the block world for
 * the few checks the snapshot cannot answer, light, randomness and the sink
 * for child particles. Bound to the current world once per tick.
 *
 * Read from the particle worker thread during a step: everything here is
 * either immutable during the step or only read. Vanilla particles go
 * through {@link #vanillaEffects()}.
 */
@SideOnly(Side.CLIENT)
public final class ParticleEnvironment {

    /** Lightmap value outside loaded chunks: no block and no sky light. */
    private static final int NO_LIGHTMAP = 0;
    /** Ambient colour factor = floor + block brightness x gain. */
    private static final float AMBIENT_FLOOR = 0.35f;
    private static final float AMBIENT_GAIN = 0.65f;
    private static final float FULL_AMBIENT = 1.0f;
    /** Sky light term of getLightBrightnessForSkyBlocks: 0 = use the world value. */
    private static final int NO_EXTRA_BLOCK_LIGHT = 0;
    /** Surface colour of columns the snapshot does not know yet. */
    private static final int FALLBACK_SURFACE_COLOR = MapColor.sandColor.colorValue;

    private final WorldView view;
    private final ParticleSink sink;
    private final ChunkPresence presence;
    private final Services services;
    private final WaterTint waterTint;
    private final Random random = new Random();
    private final VanillaEffects vanillaEffects = new VanillaEffects();
    private WorldClient world;
    private long tick;

    public ParticleEnvironment(WorldView view, ParticleSink sink, ChunkPresence presence, Services services) {
        this.view = view;
        this.sink = sink;
        this.presence = presence;
        this.services = services;
        this.waterTint = new WaterTint(view, services.settings);
    }

    /**
     * Shared client objects particles read: settings, camera, wind, sprites
     * and the trace database. Grouped so the environment constructor stays
     * readable; all of them are created by the composition root.
     */
    public static final class Services {
        final WeatherSettings settings;
        final ParticleReach reach;
        final ClientCamera camera;
        final WindField wind;
        final WeatherSprites sprites;
        final ParticleTraceDatabase traces;

        public Services(WeatherSettings settings, ParticleReach reach, ClientCamera camera, WindField wind,
                WeatherSprites sprites, ParticleTraceDatabase traces) {
            this.settings = settings;
            this.reach = reach;
            this.camera = camera;
            this.wind = wind;
            this.sprites = sprites;
            this.traces = traces;
        }
    }

    public WeatherSettings settings() {
        return services.settings;
    }

    public ClientCamera camera() {
        return services.camera;
    }

    public WindField wind() {
        return services.wind;
    }

    public WeatherSprites sprites() {
        return services.sprites;
    }

    public ParticleTraceDatabase traces() {
        return services.traces;
    }

    public ParticleReach reach() {
        return services.reach;
    }

    public void bind(WorldClient world, long tick) {
        this.world = world;
        this.tick = tick;
    }

    public VanillaEffects vanillaEffects() {
        return vanillaEffects;
    }

    public WorldClient world() {
        return world;
    }

    public WorldView view() {
        return view;
    }

    public ParticleSink sink() {
        return sink;
    }

    public Random random() {
        return random;
    }

    public WaterTint waterTint() {
        return waterTint;
    }

    public long tick() {
        return tick;
    }

    /** Real block, for contact checks the snapshot cannot answer (walls, water bodies). */
    public Block block(int x, int y, int z) {
        return world.getBlock(x, y, z);
    }

    public int blockMetadata(int x, int y, int z) {
        return world.getBlockMetadata(x, y, z);
    }

    /** Map colour of the surface block, a sand colour while unknown. */
    public int surfaceColor(int x, int z) {
        int color = view.surfaceColor(x, z);
        return color == WorldView.NO_COLOR ? FALLBACK_SURFACE_COLOR : color;
    }

    public int lightmap(int x, int y, int z) {
        if (world == null || !presence.hasColumn(x, z)) return NO_LIGHTMAP;
        return world.getLightBrightnessForSkyBlocks(x, y, z, NO_EXTRA_BLOCK_LIGHT);
    }

    public float ambient(int x, int y, int z) {
        if (world == null || !presence.hasColumn(x, z)) return FULL_AMBIENT;
        return AMBIENT_FLOOR + world.getLightBrightness(x, y, z) * AMBIENT_GAIN;
    }
}
