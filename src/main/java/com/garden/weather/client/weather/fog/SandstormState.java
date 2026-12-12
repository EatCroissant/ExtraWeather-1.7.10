package com.garden.weather.client.weather.fog;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.ClimateBlend;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;

/**
 * Sandstorm parameters, computed once per tick so that the fog events (three
 * per frame) only read fields and never touch the world.
 *
 * {@link #presence()} is the share of desert around the camera, eased over
 * time: the fog thickens over the border band instead of switching at the
 * block where the biome changes.
 */
@SideOnly(Side.CLIENT)
public final class SandstormState implements WeatherSubsystem {

    /** Rain strength above which a sandstorm counts as hard even without thunder. */
    private static final float HARD_STORM_STRENGTH = 0.75f;
    /** Partial tick for world queries made once per tick. */
    private static final float WHOLE_TICK = 1.0f;
    /** Lowest block sampled for the tint (the bedrock row is never sand). */
    private static final int MIN_TINT_Y = 1;

    /** Fog colour = base + map colour of the local sand x gain, per RGB channel. */
    private static final float[] TINT_BASE = { 0.28f, 0.27f, 0.23f };
    private static final float[] TINT_GAIN = { 0.52f, 0.50f, 0.42f };
    /** Used until the first sample, e.g. while the column is not in the snapshot. */
    private static final float[] DEFAULT_TINT = { 0.56f, 0.53f, 0.46f };
    private static final int[] CHANNEL_SHIFTS = { 16, 8, 0 };
    private static final int CHANNEL_MASK = 0xFF;
    private static final float CHANNEL_MAX = 255.0f;

    /** Desert share is sampled in this radius: the climate blend band on both sides. */
    private static final int PRESENCE_RADIUS = (int) Math.ceil(ClimateBlend.RADIUS * 2.0);
    private static final int PRESENCE_STEP = 3;
    /** Largest change of presence per tick: about a second from clear to full storm. */
    private static final float PRESENCE_EASE = 0.05f;
    /** Below this the storm has no visible effect and vanilla fog is left alone. */
    private static final float MIN_PRESENCE = 0.01f;
    /** Clouds disappear once the storm covers half the view. */
    private static final float CLOUD_PRESENCE = 0.5f;
    private final WorldView worldView;
    private final WeatherSettings settings;
    private final CloudSuppressor clouds = new CloudSuppressor();
    private final float[] tint = DEFAULT_TINT.clone();
    private boolean active;
    private float presence;
    private boolean hardStorm;
    private float sunBrightness;

    public SandstormState(WorldView worldView, WeatherSettings settings) {
        this.worldView = worldView;
        this.settings = settings;
    }

    @Override
    public String name() {
        return "sandstorm";
    }

    @Override
    public void tick(TickContext ctx) {
        WorldClient world = ctx.world();
        Entity camera = ctx.view();
        int x = (int) Math.floor(camera.posX);
        int z = (int) Math.floor(camera.posZ);
        boolean raining = world.isRaining() || settings.alwaysRaining();
        float target = raining ? desertShare(x, z) : 0.0f;
        presence += Math.max(-PRESENCE_EASE, Math.min(PRESENCE_EASE, target - presence));
        active = presence > MIN_PRESENCE;
        if (presence < CLOUD_PRESENCE) {
            clouds.restore(Minecraft.getMinecraft().gameSettings);
        } else {
            clouds.suppress(Minecraft.getMinecraft().gameSettings);
        }
        if (!active) return;
        hardStorm = world.isThundering() || world.getRainStrength(WHOLE_TICK) > HARD_STORM_STRENGTH;
        sunBrightness = world.getSunBrightness(WHOLE_TICK);
        sampleTint(world, x, z);
    }

    @Override
    public void reset() {
        active = false;
        presence = 0.0f;
        clouds.restore(Minecraft.getMinecraft().gameSettings);
    }

    public boolean isActive() {
        return active;
    }

    /** 0 outside the desert, 1 deep inside it. */
    public float presence() {
        return presence;
    }

    public boolean isHardStorm() {
        return hardStorm;
    }

    public float sunBrightness() {
        return sunBrightness;
    }

    /** Fog tint channel: 0 red, 1 green, 2 blue. */
    public float tint(int channel) {
        return tint[channel];
    }

    /** Share of known columns around the camera that have sand weather. */
    private float desertShare(int centerX, int centerZ) {
        int sand = 0, known = 0;
        for (int dx = -PRESENCE_RADIUS; dx <= PRESENCE_RADIUS; dx += PRESENCE_STEP) {
            for (int dz = -PRESENCE_RADIUS; dz <= PRESENCE_RADIUS; dz += PRESENCE_STEP) {
                if (dx * dx + dz * dz > PRESENCE_RADIUS * PRESENCE_RADIUS) continue;
                int x = centerX + dx, z = centerZ + dz;
                if (!worldView.isKnown(x, z)) continue;
                known++;
                if (worldView.precipitation(x, z) == PrecipitationType.SAND) sand++;
            }
        }
        return known == 0 ? 0.0f : (float) sand / known;
    }

    /** Fog follows the colour of the local sand: one block per tick. */
    private void sampleTint(WorldClient world, int x, int z) {
        int y = Math.max(MIN_TINT_Y, worldView.surface(x, z) - 1);
        Block block = world.getBlock(x, y, z);
        int color = block.getMapColor(world.getBlockMetadata(x, y, z)).colorValue;
        for (int channel = 0; channel < tint.length; channel++) {
            float value = ((color >>> CHANNEL_SHIFTS[channel]) & CHANNEL_MASK) / CHANNEL_MAX;
            tint[channel] = TINT_BASE[channel] + value * TINT_GAIN[channel];
        }
    }
}
