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
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class WeatherParticleSpawner {
    private static final int NONE = 0;
    private static final int RAIN = 1;
    private static final int SNOW = 2;
    private static final int SAND = 3;
    private static final int SEASON_CACHE_REFRESH_TICKS = 200;
    private static final Random RAND = new Random();
    private static boolean loggedFirstSpawn;
    private static boolean hasLastPosition;
    private static double lastX;
    private static double lastZ;
    private static PointCache pointCache;
    private static double coverageRemainder;
    private static WorldClient cachedWorld;
    private static int lastLocalCategory = -1;
    private static long lastSeasonCacheRefreshTick = Long.MIN_VALUE;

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

        if (cachedWorld != level) {
            cachedWorld = level;
            pointCache = null;
            coverageRemainder = 0.0;
            lastLocalCategory = -1;
            lastSeasonCacheRefreshTick = Long.MIN_VALUE;
        }
        int localX = (int) Math.floor(entity.posX);
        int localY = (int) Math.floor(entity.posY);
        int localZ = (int) Math.floor(entity.posZ);
        int localCategory = precipitation(level, localX, localY, localZ);
        if (localCategory != lastLocalCategory) {
            pointCache = null;
            coverageRemainder = 0.0;
            lastLocalCategory = localCategory;
        }
        long worldTick = level.getTotalWorldTime();
        if (Loader.isModLoaded("sereneseasons")
                && (lastSeasonCacheRefreshTick == Long.MIN_VALUE
                        || worldTick < lastSeasonCacheRefreshTick
                        || worldTick - lastSeasonCacheRefreshTick >= SEASON_CACHE_REFRESH_TICKS)) {
            pointCache = null;
            coverageRemainder = 0.0;
            lastSeasonCacheRefreshTick = worldTick;
        }

        float strength = level.getRainStrength(1.0f);
        boolean storm = level.isThundering();
        int base = storm ? ModConfig.particleStormDensity : ModConfig.particleDensity;
        BiomeGenBase localBiome = level.getBiomeGenForCoords(
                (int) Math.floor(entity.posX), (int) Math.floor(entity.posZ));
        float humidity = humidityFactor(localBiome);
        int density = ModConfig.alwaysRaining
                ? Math.max(1, Math.round(base * humidity))
                : Math.max(0, Math.round(base * strength * humidity));
        double moved = hasLastPosition
                ? Math.sqrt((entity.posX - lastX) * (entity.posX - lastX)
                        + (entity.posZ - lastZ) * (entity.posZ - lastZ))
                : 0.0;
        lastX = entity.posX;
        lastZ = entity.posZ;
        hasLastPosition = true;
        int movementBoost = Math.min(density, (int) Math.ceil(moved * 4.0));
        float radius = ModConfig.particleRadius;
        PointCache cache = getPointCache(level, entity, (int) radius);
        int requested = density + movementBoost;
        double coverage = cache.weatherCoverage(allowSand);
        double coveredRequests = requested * coverage + coverageRemainder;
        int spawnCount = (int) Math.floor(coveredRequests);
        coverageRemainder = coveredRequests - spawnCount;

        for (int pass = 0; pass < spawnCount; pass++) {
            int category = cache.randomCategory(RAND, allowSand);
            int packed = cache.randomPoint(RAND, category);
            if (packed == Integer.MIN_VALUE) continue;
            double x = entity.posX + cache.offsetX(packed);
            double z = entity.posZ + cache.offsetZ(packed);

            // Sample a vertical band around the player. Do not lift points to
            // terrain + 2: that creates a visible horizontal wall over mountains.
            double y = entity.posY - 4.0 + RAND.nextDouble() * 16.0;
            spawnParticle(level, x, y, z, category, allowSand);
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
        pointCache = null;
        coverageRemainder = 0.0;
        cachedWorld = null;
        lastLocalCategory = -1;
        lastSeasonCacheRefreshTick = Long.MIN_VALUE;
    }

    private static void spawnParticle(WorldClient level, double x, double y, double z,
            int precipitation, boolean allowSand) {
        if (!ModConfig.spawnAboveClouds && y > ModConfig.cloudHeight) {
            y = ModConfig.cloudHeight;
        }
        if (!level.blockExists((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))) {
            return;
        }

        boolean desertSand = precipitation == SAND;
        if (allowSand && precipitation != SAND && ModConfig.doFogParticles
                && ExtraWeather.canSpawnFog()
                && level.rand.nextFloat() < ModConfig.Fog.density / 100.0f) {
            ParticleManager.add(new FogFX(level, x, y, z));
        }
        double[] corrected = compensateSpawn(level, x, y, z, precipitation);
        x = corrected[0];
        z = corrected[1];
        if (!level.blockExists((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))) {
            return;
        }

        // Wind compensation must not move a particle into another weather
        // category. At biome borders the source and final coordinates can
        // disagree, so validate the final spawn position before construction.
        int finalX = (int) Math.floor(x);
        int finalZ = (int) Math.floor(z);
        boolean finalSnow = isSnowBiome(level, finalX, (int) Math.floor(y), finalZ);
        if (precipitation == RAIN && finalSnow
                || precipitation == SNOW && !finalSnow) {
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
                    && level.rand.nextFloat() < ModConfig.Rain.density / 100.0f * 0.70f) {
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

    /** Map biome rainfall to the documented 0.5..1.5 local density range. */
    private static float humidityFactor(BiomeGenBase biome) {
        if (biome == null) return 1.0f;
        return Math.max(0.5f, Math.min(1.5f, 0.5f + biome.rainfall));
    }

    public static boolean isSnowBiome(WorldClient level, int x, int y, int z) {
        BiomeGenBase biome = level.getBiomeGenForCoords(x, z);
        int surface = level.getPrecipitationHeight(x, z);
        int climateY = surface > 0 ? surface : y;
        // Forge routes this method through WorldProvider in vanilla. The
        // Serene Seasons 1.7.10 mixin replaces canSnowAtBody with its adjusted
        // seasonal temperature, biome and dimension checks.
        return biome.getEnableSnow()
                || level.canSnowAtBody(x, climateY, z, false);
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

    private static PointCache getPointCache(WorldClient level, Entity entity, int radius) {
        int cx = (int) Math.floor(entity.posX);
        int cz = (int) Math.floor(entity.posZ);
        if (pointCache == null || !pointCache.matches(cx, cz, radius)) {
            pointCache = new PointCache(level, cx, cz, radius);
        }
        return pointCache;
    }

    /** Compact biome classification cache for the current horizontal area. */
    private static final class PointCache {
        private final int centerX;
        private final int centerZ;
        private final int radius;
        private final WorldClient world;
        private final short[] rain;
        private final short[] snow;
        private final short[] sand;
        private final int sampledPoints;

        PointCache(WorldClient level, int centerX, int centerZ, int radius) {
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.radius = radius;
            this.world = level;
            int side = radius * 2 + 1;
            int maxPoints = side * side;
            short[] rainWork = new short[maxPoints];
            short[] snowWork = new short[maxPoints];
            short[] sandWork = new short[maxPoints];
            int rainSize = 0;
            int snowSize = 0;
            int sandSize = 0;
            int sampled = 0;
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (dx * dx + dz * dz > radius * radius) continue;
                    int x = centerX + dx;
                    int z = centerZ + dz;
                    int surface = level.getPrecipitationHeight(x, z);
                    if (!level.blockExists(x, Math.max(0, surface), z)) continue;
                    sampled++;
                    int category = classify(level, x, surface, z);
                    short packed = (short) (((dx + radius) << 8) | (dz + radius));
                    if (category == RAIN) rainWork[rainSize++] = packed;
                    else if (category == SNOW) snowWork[snowSize++] = packed;
                    else if (category == SAND) sandWork[sandSize++] = packed;
                }
            }
            this.rain = trim(rainWork, rainSize);
            this.snow = trim(snowWork, snowSize);
            this.sand = trim(sandWork, sandSize);
            this.sampledPoints = sampled;
        }

        boolean matches(int x, int z, int radius) {
            return this.world == Minecraft.getMinecraft().theWorld
                    && this.centerX == x && this.centerZ == z && this.radius == radius;
        }

        boolean hasWeather(boolean allowSand) {
            return rain.length > 0 || snow.length > 0 || allowSand && sand.length > 0;
        }

        double weatherCoverage(boolean allowSand) {
            if (sampledPoints == 0) return 0.0;
            int weatherPoints = rain.length + snow.length;
            if (allowSand) weatherPoints += sand.length;
            return Math.min(1.0, (double) weatherPoints / sampledPoints);
        }

        int randomCategory(Random random, boolean allowSand) {
            int total = rain.length + snow.length + (allowSand ? sand.length : 0);
            if (total <= 0) return NONE;
            int selected = random.nextInt(total);
            if (selected < rain.length) return RAIN;
            selected -= rain.length;
            if (selected < snow.length) return SNOW;
            if (allowSand && sand.length > 0) return SAND;
            return NONE;
        }

        int randomPoint(Random random, int category) {
            short[] points = category == RAIN ? rain : category == SNOW ? snow : sand;
            if (points.length == 0) return Integer.MIN_VALUE;
            return points[random.nextInt(points.length)] & 0xffff;
        }

        int offsetX(int packed) {
            return ((packed >>> 8) & 0xff) - radius;
        }

        int offsetZ(int packed) {
            return (packed & 0xff) - radius;
        }

        private static short[] trim(short[] source, int size) {
            short[] result = new short[size];
            System.arraycopy(source, 0, result, 0, size);
            return result;
        }

        private static int classify(WorldClient level, int x, int y, int z) {
            if (isSnowBiome(level, x, y, z)) return SNOW;
            BiomeGenBase biome = level.getBiomeGenForCoords(x, z);
            if (biome.canSpawnLightningBolt()) return RAIN;
            if (doesThisBlockHaveDustBlowing(level, x, y, z)) return SAND;
            return NONE;
        }
    }

    private WeatherParticleSpawner() {}
}
