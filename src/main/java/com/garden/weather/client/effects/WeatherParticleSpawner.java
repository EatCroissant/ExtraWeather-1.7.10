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
import com.garden.weather.ExtraWeather;
import com.garden.weather.particle.dust.DustFX;
import com.garden.weather.particle.dust.DustMoteFX;
import com.garden.weather.particle.fog.FogFX;
import com.garden.weather.particle.fog.GroundFogFX;
import com.garden.weather.particle.rain.RainFX;
import com.garden.weather.particle.fog.SandFogFX;
import com.garden.weather.particle.atmospheric.ShrubFX;
import com.garden.weather.client.effects.ParticleManager;
import com.garden.weather.particle.snow.SnowFX;
import java.util.Random;
import java.util.Locale;
import net.minecraft.block.Block;
import net.minecraft.block.BlockSand;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.world.biome.BiomeGenBase;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class WeatherParticleSpawner {
    private static final int NONE = 0;
    private static final int RAIN = 1;
    private static final int SNOW = 2;
    private static final Random RAND = new Random();
    private static boolean loggedFirstSpawn;
    private static boolean hasLastPosition;
    private static double lastX;
    private static double lastZ;

    public static void update() {
        update(true);
    }

    /**
     * The generic emitter still runs in a desert so rain can reach river and
     * other neighboring biomes. The dedicated desert emitter owns sand.
     */
    public static void update(boolean allowSand) {
        Minecraft mc = Minecraft.getMinecraft();
        WorldClient level = mc.theWorld;
        Entity entity = mc.renderViewEntity;
        if (level == null || entity == null) return;
        if (!level.isRaining() && !ModConfig.alwaysRaining) return;

        float strength = level.getRainStrength(1.0f);
        boolean storm = level.isThundering();
        int base = storm ? ModConfig.particleStormDensity : ModConfig.particleDensity;
        int density = ModConfig.alwaysRaining ? base : (int) (base * strength);
        double moved = hasLastPosition
                ? Math.sqrt((entity.posX - lastX) * (entity.posX - lastX)
                        + (entity.posZ - lastZ) * (entity.posZ - lastZ))
                : 0.0;
        lastX = entity.posX;
        lastZ = entity.posZ;
        hasLastPosition = true;
        int movementBoost = Math.min(density, (int) Math.ceil(moved * 4.0));
        int spawnCount = density + movementBoost;
        float radius = ModConfig.particleRadius;

        int start = spawnCount > 0 ? RAND.nextInt(spawnCount) : 0;
        for (int pass = 0; pass < spawnCount; pass++) {
            // Sample area, not a sphere: every horizontal direction gets the same share.
            double angle = Math.PI * 2.0 * ((pass + start) % spawnCount + RAND.nextDouble()) / spawnCount;
            double distance = radius * Math.sqrt(RAND.nextDouble());
            double x = entity.posX + Math.cos(angle) * distance;
            double z = entity.posZ + Math.sin(angle) * distance;

            // Sample a vertical band around the player. Do not lift points to
            // terrain + 2: that creates a visible horizontal wall over mountains.
            double y = entity.posY - 4.0 + RAND.nextDouble() * 16.0;
            spawnParticle(level, x, y, z, allowSand);
        }

        // Desert haze is a separate horizontal volume. The generic fog
        // particle is a vertical billboard and must not be used for sand.
        BiomeGenBase playerBiome = level.getBiomeGenForCoords(
                (int) Math.floor(entity.posX), (int) Math.floor(entity.posZ));
        if (allowSand && isDesertBiome(playerBiome)) {
            spawnDistantSandFog(level, entity);
        }
    }

    public static void resetPositionTracking() {
        hasLastPosition = false;
    }

    private static void spawnParticle(WorldClient level, double x, double y, double z,
            boolean allowSand) {
        if (!ModConfig.spawnAboveClouds && y > ModConfig.cloudHeight) {
            y = ModConfig.cloudHeight;
        }

        int precipitation = precipitation(level, (int) x, (int) y, (int) z);
        boolean desertSand = doesThisBlockHaveDustBlowing(level, (int) x, (int) y, (int) z);
        if (!desertSand && ModConfig.doFogParticles && ExtraWeather.canSpawnFog()
                && level.rand.nextFloat() < ModConfig.Fog.density / 100.0f) {
            ParticleManager.add(new FogFX(level, x, y, z));
        }
        double[] corrected = compensateSpawn(level, x, y, z, precipitation);
        x = corrected[0];
        z = corrected[1];

        // Wind compensation must not move a particle into another weather
        // category. At biome borders the source and final coordinates can
        // disagree, so validate the final spawn position before construction.
        int correctedPrecipitation = precipitation(level, (int) x, (int) y, (int) z);
        boolean correctedDesertSand = doesThisBlockHaveDustBlowing(
                level, (int) x, (int) y, (int) z);
        if (precipitation != correctedPrecipitation || desertSand != correctedDesertSand) {
            return;
        }
        if (precipitation == RAIN) {
            if (ModConfig.doGroundFogParticles && ExtraWeather.canSpawnFog()
                    && ExtraWeather.fogCount < ModConfig.GroundFog.density) {
                int height = level.getPrecipitationHeight((int) x, (int) z);
                if (height <= ModConfig.GroundFog.spawnHeight
                        && height >= ModConfig.GroundFog.spawnHeight - 4
                        && level.getBlock((int) x, height - 1, (int) z).getMaterial().isLiquid()) {
                    try {
                        ParticleManager.add(
                                new GroundFogFX(level, x, height + level.rand.nextFloat(), z));
                    } catch (LinkageError error) {
                        // Ground fog is optional; a missing client class must not
                        // crash the weather tick and the whole game.
                        ModConfig.doGroundFogParticles = false;
                        System.err.println("[ExtraWeather] ground fog disabled: "
                                + error.getClass().getSimpleName());
                    }
                }
            }
            if (ModConfig.doRainParticles && ExtraWeather.canSpawnRain()
                    && level.rand.nextFloat() < ModConfig.Rain.density / 100.0f) {
                RainFX fx = new RainFX(level, x, y, z);
                ParticleManager.add(fx);
                if (!loggedFirstSpawn && !fx.isDead) {
                    loggedFirstSpawn = true;
                    System.out.println("[ExtraWeather] first RainFX spawned at "
                            + (int) x + "," + (int) y + "," + (int) z);
                }
            }
        } else if (precipitation == SNOW) {
            if (ModConfig.doSnowParticles && ExtraWeather.canSpawnSnow()
                    && level.rand.nextFloat() < ModConfig.Snow.density / 100.0f) {
                ParticleManager.add(new SnowFX(level, x, y, z));
            }
        } else if (allowSand && desertSand) {
            if (ModConfig.Sand.spawnOnGround) {
                y = level.getPrecipitationHeight((int) x, (int) z);
            }
            if (ModConfig.doSandParticles && ExtraWeather.canSpawnSand()
                    && level.rand.nextFloat() < ModConfig.Sand.density / 100.0f) {
                ParticleManager.add(new DustMoteFX(level, x, y, z));
            }
            if (ModConfig.doShrubParticles && ExtraWeather.canSpawnSand()
                    && level.rand.nextFloat() < ModConfig.Shrub.density / 100.0f) {
                ParticleManager.add(new ShrubFX(level, x, y, z));
            }
        }
    }

    private static void spawnDistantSandFog(WorldClient level, Entity entity) {
        if (!ModConfig.doGroundFogParticles || !ExtraWeather.canSpawnFog()
                || ExtraWeather.fogCount >= ModConfig.GroundFog.density) {
            return;
        }
        // Fill a distant volume around the player. The ring keeps the first
        // layer out of the camera while the vertical layers provide depth.
        int clouds = 0;
        for (int attempt = 0; attempt < 24 && clouds < 4
                && ExtraWeather.canSpawnFog()
                && ExtraWeather.fogCount < ModConfig.GroundFog.density; attempt++) {
            double angle = RAND.nextDouble() * Math.PI * 2.0;
            double minDistance = Math.max(16.0, ModConfig.particleRadius * 0.65);
            double maxDistance = Math.max(minDistance + 8.0,
                    ModConfig.particleRadius * 1.6);
            double distance = minDistance + RAND.nextDouble() * (maxDistance - minDistance);
            int x = (int) Math.floor(entity.posX + Math.cos(angle) * distance);
            int z = (int) Math.floor(entity.posZ + Math.sin(angle) * distance);
            if (!doesThisBlockHaveDustBlowing(level, x, (int) entity.posY, z)) continue;

            // Keep several horizontal layers around and above the player.
            // The ring prevents a wall directly in front of the camera.
            double baseY = entity.posY - 2.0 + RAND.nextDouble() * 4.0;
            double[] layers = {0.0, 5.0, 10.0, 15.0};
            for (double layer : layers) {
                if (!ExtraWeather.canSpawnFog()
                        || ExtraWeather.fogCount >= ModConfig.GroundFog.density) break;
                ParticleManager.add(new SandFogFX(level, x + 0.5, baseY + layer, z + 0.5,
                        layer, false));
            }
            clouds++;
        }
    }

    private static double[] compensateSpawn(WorldClient level, double x, double y, double z,
            int precipitation) {
        if (WindField.spawnCompensation() <= 0.0f || precipitation == NONE) {
            return new double[] {x, z};
        }
        int surface = level.getPrecipitationHeight((int) x, (int) z);
        double fallDistance = Math.max(0.0, y - surface);
        double fallSpeed = precipitation == SNOW
                ? SnowFX.FALL_SPEED : Math.max(0.01, ModConfig.Rain.gravity);
        double fallTime = Math.max(1.0, fallDistance / fallSpeed);
        float baseWind = (float) (precipitation == SNOW
                ? ModConfig.Snow.gravity * (level.isThundering()
                        ? ModConfig.Snow.stormWindStrength : ModConfig.Snow.windStrength)
                : ModConfig.Rain.gravity * (level.isThundering()
                        ? ModConfig.Rain.stormWindStrength : ModConfig.Rain.windStrength));
        float[] wind = WindField.wind(x, z, baseWind);
        if (ModConfig.yLevelWindAdjustment) {
            float adjustment = ClientStuff.yLevelWindAdjustment(y);
            wind[0] *= adjustment;
            wind[1] *= adjustment;
        }
        double lead = Math.min(ModConfig.particleRadius - 2.0,
                Math.max(0.0, Math.sqrt(wind[0] * wind[0] + wind[1] * wind[1])
                        * fallTime * WindField.spawnCompensation()));
        double length = Math.sqrt(wind[0] * wind[0] + wind[1] * wind[1]);
        if (length > 0.0001 && lead > 0.0) {
            x -= wind[0] / length * lead;
            z -= wind[1] / length * lead;
        }
        double dx = x - ClientCamera.x;
        double dz = z - ClientCamera.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        double maxDistance = ModConfig.particleRadius - 1.0;
        if (distance > maxDistance && distance > 0.0001) {
            x = ClientCamera.x + dx / distance * maxDistance;
            z = ClientCamera.z + dz / distance * maxDistance;
        }
        return new double[] {x, z};
    }

    private static int precipitation(WorldClient level, int x, int y, int z) {
        BiomeGenBase biome = level.getBiomeGenForCoords(x, z);
        // как ваниль в renderRainSnow: canSpawnLightningBolt (rainfall > 0) или снежный биом.
        // isHighHumidity() (rainfall > 0.85) отсекал бы равнины и лес.
        // Use the climate at the local surface. Extreme Hills can contain both
        // rain and snow in one biome: altitude decides the local temperature.
        if (isSnowBiome(level, x, y, z)) return SNOW;
        if (!biome.canSpawnLightningBolt()) return NONE;
        return RAIN;
    }

    public static boolean isSnowBiome(WorldClient level, int x, int y, int z) {
        BiomeGenBase biome = level.getBiomeGenForCoords(x, z);
        int surface = level.getPrecipitationHeight(x, z);
        int climateY = surface > 0 ? surface : y;
        return biome.getEnableSnow()
                || biome.getFloatTemperature(x, climateY, z) < 0.15f;
    }

    public static boolean doesThisBlockHaveDustBlowing(WorldClient level, int x, int y, int z) {
        BiomeGenBase biome = level.getBiomeGenForCoords(x, z);
        if (!isDesertBiome(biome)) return false;
        if (precipitation(level, x, y, z) != NONE) return false;
        int top = level.getPrecipitationHeight(x, z) - 1;
        if (top < 0) return false;
        Block block = level.getBlock(x, top, z);
        return block instanceof BlockSand;
    }

    private static boolean isDesertBiome(BiomeGenBase biome) {
        if (biome == BiomeGenBase.desert || biome == BiomeGenBase.desertHills) {
            return true;
        }
        if (biome == null || biome.biomeName == null) return false;
        String name = biome.biomeName.toLowerCase(Locale.ROOT);
        // Supports desert variants from Biomes O' Plenty without enabling
        // every hot biome such as savanna, beach, jungle, or mesa forests.
        return name.contains("desert") || name.contains("dune")
                || name.contains("arid") || name.contains("xeric");
    }

    private WeatherParticleSpawner() {}
}
