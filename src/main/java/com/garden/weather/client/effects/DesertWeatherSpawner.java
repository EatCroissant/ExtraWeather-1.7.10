package com.garden.weather.client.effects;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import com.garden.weather.ModConfig;
import com.garden.weather.particle.fog.DesertGroundFogFX;
import com.garden.weather.particle.dust.DesertDustMoteFX;
import com.garden.weather.particle.dust.DustFX;
import com.garden.weather.particle.atmospheric.SandstormVeilFX;
import com.garden.weather.particle.atmospheric.ShrubFX;
import java.util.Locale;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.BlockSand;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.world.biome.BiomeGenBase;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Desert storm emitter for 1.7.10.
 *
 * The emitter is intentionally not clipped to the normal weather-particle
 * budget/radius. Sand has strong horizontal advection, so a circular emitter
 * around the camera is visibly emptied on one side. Instead we maintain two
 * populations every tick:
 *
 * 1. local fill around the camera, biased toward the player;
 * 2. an up-wind feeder corridor, back-traced from the camera volume using the
 *    current wind speed and a fraction of particle lifetime.
 *
 * The feeder keeps sending particles through the camera and into the leeward
 * side, while the larger particle lifetime radius prevents that side from
 * being deleted immediately after crossing the normal particle radius.
 */
@SideOnly(Side.CLIENT)
public final class DesertWeatherSpawner {
    private static final Random RANDOM = new Random();

    private static final int MAX_SURFACE_ATTEMPTS = 120;
    private static final int SURFACE_HAZE_PER_TICK = 6;
    private static final int VEIL_PER_TICK = 9;
    private static final double FEEDER_FRACTION = 0.38;

    private static int hazePhase;
    private static int veilPhase;
    private static boolean hasLastPosition;
    private static double lastX;
    private static double lastZ;

    public static boolean isActive(WorldClient level, Entity entity) {
        return level != null && entity != null
                && isDesert(level.getBiomeGenForCoords((int) entity.posX, (int) entity.posZ));
    }

    public static void update(WorldClient level, Entity entity) {
        if (level == null || entity == null || (!level.isRaining() && !ModConfig.alwaysRaining)) {
            return;
        }

        int base = level.isThundering()
                ? ModConfig.particleStormDensity : ModConfig.particleDensity;
        int attempts = ModConfig.alwaysRaining
                ? base : (int) (base * level.getRainStrength(1.0f));
        attempts = Math.min(MAX_SURFACE_ATTEMPTS, Math.max(18, (int) (attempts * 0.72f)));

        float radius = Math.max(10.0f, ModConfig.particleRadius);
        WindBasis wind = windBasis(entity);

        double moveX = hasLastPosition ? entity.posX - lastX : 0.0;
        double moveZ = hasLastPosition ? entity.posZ - lastZ : 0.0;
        lastX = entity.posX;
        lastZ = entity.posZ;
        hasLastPosition = true;
        double againstWind = wind.speed > 0.0001 ? Math.max(0.0,
                -(moveX * wind.dirX + moveZ * wind.dirZ)) : 0.0;
        int movementBoost = (int) Math.ceil(againstWind * 24.0);
        attempts = Math.min(MAX_SURFACE_ATTEMPTS, attempts + movementBoost);

        int feederCount = Math.max(6, (int) Math.round(attempts * FEEDER_FRACTION));
        int localCount = Math.max(1, attempts - feederCount);

        // Immediate local fill. This keeps the storm dense as soon as the
        // camera enters it instead of waiting for feeder particles to arrive.
        for (int i = 0; i < localCount; i++) {
            double angle = Math.PI * 2.0
                    * (i + RANDOM.nextDouble()) / Math.max(1, localCount);
            double distance = 0.75 + biasTowardsPlayer(radius, 1.72);
            double targetX = entity.posX + Math.cos(angle) * distance;
            double targetZ = entity.posZ + Math.sin(angle) * distance;
            SpawnPoint source = sourcePoint(targetX, targetZ, wind, 28.0);
            float nearFactor = 1.0f - (float) Math.min(1.0,
                    distance / Math.max(1.0, radius));
            spawnSurface(level, source.x, source.z, nearFactor);
        }

        // Wind-compensated feeder. The origin is placed upstream by the
        // distance a dust mote is expected to travel through much of its life.
        // Lateral jitter makes this a broad curtain, not a single line.
        for (int i = 0; i < feederCount; i++) {
            SpawnPoint p = feederPoint(entity, wind, radius, 85.0, i, feederCount);
            float nearFactor = 0.28f + RANDOM.nextFloat() * 0.28f;
            spawnSurface(level, p.x, p.z, nearFactor);
        }

        if (isDesert(level.getBiomeGenForCoords((int) entity.posX, (int) entity.posZ))) {
            spawnGroundHaze(level, entity, radius, wind);
            spawnVeil(level, entity, radius, wind);
        }
    }

    public static void resetPositionTracking() {
        hasLastPosition = false;
    }

    private static void spawnSurface(WorldClient level, double x, double z, float nearFactor) {
        int ix = (int) Math.floor(x);
        int iz = (int) Math.floor(z);
        if (!isDesertSand(level, ix, iz)) return;

        int surface = level.getPrecipitationHeight(ix, iz);
        double y = surface + RANDOM.nextDouble() * 0.45;

        float sandChance = (ModConfig.Sand.density / 100.0f)
                * (0.52f + nearFactor * 1.00f);
        if (ModConfig.doSandParticles
                && level.rand.nextFloat() < sandChance) {
            ParticleManager.add(new DesertDustMoteFX(level,
                    x + RANDOM.nextDouble(), y, z + RANDOM.nextDouble()));

            float bigDustChance = 0.08f + nearFactor * 0.30f;
            if (level.rand.nextFloat() < bigDustChance) {
                ParticleManager.add(new DustFX(level,
                        x + RANDOM.nextDouble(),
                        y + RANDOM.nextDouble() * 0.45,
                        z + RANDOM.nextDouble()));
            }
        }

        if (ModConfig.doShrubParticles
                && nearFactor < 0.45f
                && level.rand.nextFloat() < ModConfig.Shrub.density / 100.0f) {
            ParticleManager.add(new ShrubFX(level, x + 0.5, y, z + 0.5));
        }
    }

    private static void spawnGroundHaze(WorldClient level, Entity entity,
            float radius, WindBasis wind) {
        if (!ModConfig.doGroundFogParticles) return;

        for (int i = 0; i < SURFACE_HAZE_PER_TICK; i++) {
            boolean feeder = (i & 1) == 0;
            double x;
            double z;

            if (feeder) {
                SpawnPoint p = feederPoint(entity, wind, radius * 0.85, 55.0,
                        hazePhase + i, SURFACE_HAZE_PER_TICK);
                x = p.x;
                z = p.z;
            } else {
                double angle = Math.PI * 2.0
                        * (hazePhase + i + RANDOM.nextDouble() * 0.8)
                        / SURFACE_HAZE_PER_TICK;
                double distance = 2.0 + biasTowardsPlayer(radius * 0.82, 1.42);
                x = entity.posX + Math.cos(angle) * distance;
                z = entity.posZ + Math.sin(angle) * distance;
            }

            int ix = (int) Math.floor(x);
            int iz = (int) Math.floor(z);
            if (!isDesertSand(level, ix, iz)) continue;

            int surface = level.getPrecipitationHeight(ix, iz);
            ParticleManager.add(new DesertGroundFogFX(level,
                    x + (RANDOM.nextDouble() - 0.5) * 1.0,
                    surface + 0.1,
                    z + (RANDOM.nextDouble() - 0.5) * 1.0));
        }

        hazePhase = (hazePhase + 1) % Math.max(1, SURFACE_HAZE_PER_TICK);
    }

    private static void spawnVeil(WorldClient level, Entity entity,
            float radius, WindBasis wind) {
        int local = 5;
        int feeder = Math.max(1, VEIL_PER_TICK - local);

        // Dense near-camera veil.
        for (int i = 0; i < local; i++) {
            double angle = Math.PI * 2.0
                    * (veilPhase + i + RANDOM.nextDouble() * 0.7) / local;
            double distance = 1.2 + biasTowardsPlayer(Math.min(13.0, radius * 0.62), 2.10);
            double x = entity.posX + Math.cos(angle) * distance;
            double z = entity.posZ + Math.sin(angle) * distance;
            if (!isDesertAirColumn(level, (int) Math.floor(x), (int) Math.floor(z))) continue;

            double y = entity.posY - 1.4 + RANDOM.nextDouble() * 3.8;
            ParticleManager.add(new SandstormVeilFX(level, x, y, z));
        }

        // Continuous upstream curtain. These layers are allowed farther than
        // the normal particle radius and drift through the camera volume.
        for (int i = 0; i < feeder; i++) {
            SpawnPoint p = feederPoint(entity, wind, radius, 65.0,
                    veilPhase + i, feeder);
            if (!isDesertAirColumn(level, (int) Math.floor(p.x), (int) Math.floor(p.z))) continue;

            double y = entity.posY - 1.6 + RANDOM.nextDouble() * 4.2;
            ParticleManager.add(new SandstormVeilFX(level, p.x, y, p.z));
        }

        veilPhase = (veilPhase + 1) % Math.max(1, VEIL_PER_TICK);
    }

    /**
     * Back-trace a desired camera-space storm sample against the current wind.
     * expectedTicks controls how far the source corridor extends upstream.
     */
    private static SpawnPoint feederPoint(Entity entity, WindBasis wind,
            double radius, double expectedTicks, int index, int count) {
        double phase = (index + RANDOM.nextDouble()) / Math.max(1.0, count);
        double lateral = (RANDOM.nextDouble() * 2.0 - 1.0) * radius * 0.90;

        // Strong wind needs a longer source corridor. Keep a useful minimum
        // even when the wind field is nearly still so the curtain never
        // collapses into a ring around the camera.
        double travel = Math.max(radius * 0.85,
                wind.speed * expectedTicks * (0.65 + RANDOM.nextDouble() * 0.70));
        double upstream = radius * 0.35 + travel * (0.35 + phase * 0.90);

        // Slight downwind spread around the intended arrival strip prevents a
        // narrow seam when the local fill and feeder overlap.
        double alongJitter = (RANDOM.nextDouble() - 0.5) * radius * 0.35;
        double along = -upstream + alongJitter;

        double x = entity.posX + wind.dirX * along + wind.sideX * lateral;
        double z = entity.posZ + wind.dirZ * along + wind.sideZ * lateral;
        return new SpawnPoint(x, z);
    }

    /** Place a local sample upstream so it arrives at the chosen target area. */
    private static SpawnPoint sourcePoint(double targetX, double targetZ,
            WindBasis wind, double expectedTicks) {
        double travel = wind.speed * expectedTicks
                * (0.75 + RANDOM.nextDouble() * 0.50);
        return new SpawnPoint(targetX - wind.dirX * travel,
                targetZ - wind.dirZ * travel);
    }

    private static WindBasis windBasis(Entity entity) {
        float[] w = WindField.wind(entity.posX, entity.posZ,
                (float) (ModConfig.Sand.windStrength * ModConfig.Sand.windMultiplier));
        double speed = Math.sqrt(w[0] * w[0] + w[1] * w[1]);
        if (speed < 0.0001) {
            return new WindBasis(1.0, 0.0, 0.0);
        }
        double dirX = w[0] / speed;
        double dirZ = w[1] / speed;
        return new WindBasis(dirX, dirZ, speed);
    }

    private static double biasTowardsPlayer(double radius, double exponent) {
        return Math.pow(RANDOM.nextDouble(), exponent) * radius;
    }

    private static boolean isDesertAirColumn(WorldClient level, int x, int z) {
        return isDesert(level.getBiomeGenForCoords(x, z));
    }

    private static boolean isDesertSand(WorldClient level, int x, int z) {
        BiomeGenBase biome = level.getBiomeGenForCoords(x, z);
        if (!isDesert(biome)) return false;
        int surface = level.getPrecipitationHeight(x, z) - 1;
        if (surface < 0) return false;
        Block block = level.getBlock(x, surface, z);
        return block instanceof BlockSand;
    }

    private static boolean isDesert(BiomeGenBase biome) {
        if (biome == BiomeGenBase.desert || biome == BiomeGenBase.desertHills) return true;
        if (biome == null || biome.biomeName == null) return false;
        String name = biome.biomeName.toLowerCase(Locale.ROOT);
        return name.contains("desert") || name.contains("dune")
                || name.contains("arid") || name.contains("xeric");
    }

    private static final class SpawnPoint {
        final double x;
        final double z;

        SpawnPoint(double x, double z) {
            this.x = x;
            this.z = z;
        }
    }

    private static final class WindBasis {
        final double dirX;
        final double dirZ;
        final double sideX;
        final double sideZ;
        final double speed;

        WindBasis(double dirX, double dirZ, double speed) {
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.sideX = -dirZ;
            this.sideZ = dirX;
            this.speed = speed;
        }
    }

    private DesertWeatherSpawner() {}
}
