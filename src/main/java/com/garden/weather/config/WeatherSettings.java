package com.garden.weather.config;

import net.minecraftforge.common.config.Configuration;

/**
 * Values of the mod configuration, one instance per game, owned by
 * {@link ModConfig} and handed to whoever needs it.
 *
 * Generated from one field spec (see docs/ARCHITECTURE.md). Only the
 * {@code config} package writes the fields (loading and the options
 * screen); everything else reads through the getters.
 *
 * Common side: the server proxy loads it too, it touches no client class.
 *
 * Threads: written on the main thread only. The particle worker reads
 * during a step; a value changed mid-step is seen at the latest by the next
 * step, which the step hand-off orders after the write.
 */
public final class WeatherSettings {

    static final int MIN_TINT_MIX = 0;
    static final int MAX_TINT_MIX = 100;
    private static final int DEFAULT_MAX_PARTICLE_AMOUNT = 1500;
    private static final int DEFAULT_PARTICLE_DENSITY = 100;
    private static final int DEFAULT_PARTICLE_STORM_DENSITY = 200;
    private static final int DEFAULT_PARTICLE_RADIUS = 25;
    private static final boolean DEFAULT_RENDER_VANILLA_WEATHER = false;
    private static final boolean DEFAULT_TICK_VANILLA_WEATHER = false;
    private static final boolean DEFAULT_BIOME_TINT = true;
    private static final int DEFAULT_TINT_MIX = 50;
    private static final boolean DEFAULT_SPAWN_ABOVE_CLOUDS = false;
    private static final int DEFAULT_CLOUD_HEIGHT = 191;
    private static final boolean DEFAULT_ALWAYS_RAINING = false;
    private static final boolean DEFAULT_Y_LEVEL_WIND_ADJUSTMENT = true;
    private static final boolean DEFAULT_COMPACT_OPTIONS = true;
    private static final boolean DEFAULT_DEBUG_LOGGING = false;
    private static final boolean DEFAULT_ASYNC_PARTICLES = true;
    private static final boolean DEFAULT_DO_RAIN_PARTICLES = true;
    private static final boolean DEFAULT_DO_SPLASH_PARTICLES = true;
    private static final boolean DEFAULT_DO_RIPPLE_PARTICLES = true;
    private static final boolean DEFAULT_DO_STREAK_PARTICLES = true;
    private static final boolean DEFAULT_DO_SNOW_PARTICLES = true;
    private static final boolean DEFAULT_DO_SAND_PARTICLES = true;
    private static final boolean DEFAULT_DO_SHRUB_PARTICLES = true;
    private static final boolean DEFAULT_DO_SCENE_FOG = true;
    private static final boolean DEFAULT_DO_GROUND_FOG_PARTICLES = true;
    private static final boolean DEFAULT_DO_RAIN_SOUNDS = true;
    private static final boolean DEFAULT_DO_SNOW_SOUNDS = true;
    private static final boolean DEFAULT_DO_SAND_SOUNDS = true;

    /** Upper bound of live particles per kind. */
    int maxParticleAmount = DEFAULT_MAX_PARTICLE_AMOUNT;
    /** Spawn attempts per tick in rain. */
    int particleDensity = DEFAULT_PARTICLE_DENSITY;
    /** Spawn attempts per tick in a thunderstorm. */
    int particleStormDensity = DEFAULT_PARTICLE_STORM_DENSITY;
    /** Radius of the rain, snow and fog emitter, blocks. */
    int particleRadius = DEFAULT_PARTICLE_RADIUS;
    /** Keep vanilla rain rendering and sounds. */
    boolean renderVanillaWeather = DEFAULT_RENDER_VANILLA_WEATHER;
    /** Keep vanilla rain impact particles. */
    boolean tickVanillaWeather = DEFAULT_TICK_VANILLA_WEATHER;
    /** Tint rain and splashes with the biome water colour. */
    boolean biomeTint = DEFAULT_BIOME_TINT;
    /** Share of the biome colour in the tint, percent. */
    int tintMix = DEFAULT_TINT_MIX;
    /** Allow spawns above the cloud height. */
    boolean spawnAboveClouds = DEFAULT_SPAWN_ABOVE_CLOUDS;
    /** Highest spawn height unless spawnAboveClouds. */
    int cloudHeight = DEFAULT_CLOUD_HEIGHT;
    /** Debug: weather even when the world is clear. */
    boolean alwaysRaining = DEFAULT_ALWAYS_RAINING;
    /** Weaker wind near the ground. */
    boolean yLevelWindAdjustment = DEFAULT_Y_LEVEL_WIND_ADJUSTMENT;
    /** Compact layout of the options screen. */
    boolean compactOptions = DEFAULT_COMPACT_OPTIONS;
    /** Periodic particle statistics and profiler reports in the log (debug only). */
    boolean debugLogging = DEFAULT_DEBUG_LOGGING;
    /** Simulate weather particles on a worker thread while the world renders. */
    boolean asyncParticles = DEFAULT_ASYNC_PARTICLES;
    boolean doRainParticles = DEFAULT_DO_RAIN_PARTICLES;
    boolean doSplashParticles = DEFAULT_DO_SPLASH_PARTICLES;
    boolean doRippleParticles = DEFAULT_DO_RIPPLE_PARTICLES;
    boolean doStreakParticles = DEFAULT_DO_STREAK_PARTICLES;
    boolean doSnowParticles = DEFAULT_DO_SNOW_PARTICLES;
    boolean doSandParticles = DEFAULT_DO_SAND_PARTICLES;
    boolean doShrubParticles = DEFAULT_DO_SHRUB_PARTICLES;
    boolean doSceneFog = DEFAULT_DO_SCENE_FOG;
    boolean doGroundFogParticles = DEFAULT_DO_GROUND_FOG_PARTICLES;
    boolean doRainSounds = DEFAULT_DO_RAIN_SOUNDS;
    boolean doSnowSounds = DEFAULT_DO_SNOW_SOUNDS;
    boolean doSandSounds = DEFAULT_DO_SAND_SOUNDS;

    public int maxParticleAmount() {
        return maxParticleAmount;
    }

    public int particleDensity() {
        return particleDensity;
    }

    public int particleStormDensity() {
        return particleStormDensity;
    }

    public int particleRadius() {
        return particleRadius;
    }

    public boolean renderVanillaWeather() {
        return renderVanillaWeather;
    }

    public boolean tickVanillaWeather() {
        return tickVanillaWeather;
    }

    public boolean biomeTint() {
        return biomeTint;
    }

    public int tintMix() {
        return tintMix;
    }

    public boolean spawnAboveClouds() {
        return spawnAboveClouds;
    }

    public int cloudHeight() {
        return cloudHeight;
    }

    public boolean alwaysRaining() {
        return alwaysRaining;
    }

    public boolean yLevelWindAdjustment() {
        return yLevelWindAdjustment;
    }

    public boolean compactOptions() {
        return compactOptions;
    }

    public boolean debugLogging() {
        return debugLogging;
    }

    public boolean asyncParticles() {
        return asyncParticles;
    }

    public boolean doRainParticles() {
        return doRainParticles;
    }

    public boolean doSplashParticles() {
        return doSplashParticles;
    }

    public boolean doRippleParticles() {
        return doRippleParticles;
    }

    public boolean doStreakParticles() {
        return doStreakParticles;
    }

    public boolean doSnowParticles() {
        return doSnowParticles;
    }

    public boolean doSandParticles() {
        return doSandParticles;
    }

    public boolean doShrubParticles() {
        return doShrubParticles;
    }

    public boolean doSceneFog() {
        return doSceneFog;
    }

    public boolean doGroundFogParticles() {
        return doGroundFogParticles;
    }

    public boolean doRainSounds() {
        return doRainSounds;
    }

    public boolean doSnowSounds() {
        return doSnowSounds;
    }

    public boolean doSandSounds() {
        return doSandSounds;
    }

    void load(Configuration cfg) {
        String c = "general";
        maxParticleAmount = cfg.get(c, "maxParticleAmount", maxParticleAmount).getInt();
        particleDensity = cfg.get(c, "particleDensity", particleDensity).getInt();
        particleStormDensity = cfg.get(c, "particleStormDensity", particleStormDensity).getInt();
        particleRadius = cfg.get(c, "particleRadius", particleRadius).getInt();
        renderVanillaWeather = cfg.get(c, "renderVanillaWeather", renderVanillaWeather).getBoolean();
        tickVanillaWeather = cfg.get(c, "tickVanillaWeather", tickVanillaWeather).getBoolean();
        biomeTint = cfg.get(c, "biomeTint", biomeTint).getBoolean();
        tintMix = clamp(cfg.get(c, "tintMix", tintMix).getInt(), MIN_TINT_MIX, MAX_TINT_MIX);
        spawnAboveClouds = cfg.get(c, "spawnAboveClouds", spawnAboveClouds).getBoolean();
        cloudHeight = cfg.get(c, "cloudHeight", cloudHeight).getInt();
        alwaysRaining = cfg.get(c, "alwaysRaining", alwaysRaining).getBoolean();
        yLevelWindAdjustment = cfg.get(c, "yLevelWindAdjustment", yLevelWindAdjustment).getBoolean();
        compactOptions = cfg.get(c, "compactOptions", compactOptions).getBoolean();
        debugLogging = cfg.get(c, "debugLogging", debugLogging, "Periodic particle statistics and profiler reports in the log (debug only).").getBoolean();
        asyncParticles = cfg.get(c, "asyncParticles", asyncParticles, "Simulate weather particles on a worker thread while the world renders.").getBoolean();
        doRainParticles = cfg.get(c, "doRainParticles", doRainParticles).getBoolean();
        doSplashParticles = cfg.get(c, "doSplashParticles", doSplashParticles).getBoolean();
        doRippleParticles = cfg.get(c, "doRippleParticles", doRippleParticles).getBoolean();
        doStreakParticles = cfg.get(c, "doStreakParticles", doStreakParticles).getBoolean();
        doSnowParticles = cfg.get(c, "doSnowParticles", doSnowParticles).getBoolean();
        doSandParticles = cfg.get(c, "doSandParticles", doSandParticles).getBoolean();
        doShrubParticles = cfg.get(c, "doShrubParticles", doShrubParticles).getBoolean();
        doSceneFog = cfg.get(c, "doSceneFog", doSceneFog).getBoolean();
        doGroundFogParticles = cfg.get(c, "doGroundFogParticles", doGroundFogParticles).getBoolean();
        doRainSounds = cfg.get(c, "doRainSounds", doRainSounds).getBoolean();
        doSnowSounds = cfg.get(c, "doSnowSounds", doSnowSounds).getBoolean();
        doSandSounds = cfg.get(c, "doSandSounds", doSandSounds).getBoolean();
    }

    void save(Configuration cfg) {
        String c = "general";
        cfg.get(c, "maxParticleAmount", maxParticleAmount).set(maxParticleAmount);
        cfg.get(c, "particleDensity", particleDensity).set(particleDensity);
        cfg.get(c, "particleStormDensity", particleStormDensity).set(particleStormDensity);
        cfg.get(c, "particleRadius", particleRadius).set(particleRadius);
        cfg.get(c, "renderVanillaWeather", renderVanillaWeather).set(renderVanillaWeather);
        cfg.get(c, "tickVanillaWeather", tickVanillaWeather).set(tickVanillaWeather);
        cfg.get(c, "biomeTint", biomeTint).set(biomeTint);
        cfg.get(c, "tintMix", tintMix).set(tintMix);
        cfg.get(c, "spawnAboveClouds", spawnAboveClouds).set(spawnAboveClouds);
        cfg.get(c, "cloudHeight", cloudHeight).set(cloudHeight);
        cfg.get(c, "alwaysRaining", alwaysRaining).set(alwaysRaining);
        cfg.get(c, "yLevelWindAdjustment", yLevelWindAdjustment).set(yLevelWindAdjustment);
        cfg.get(c, "compactOptions", compactOptions).set(compactOptions);
        cfg.get(c, "debugLogging", debugLogging).set(debugLogging);
        cfg.get(c, "asyncParticles", asyncParticles).set(asyncParticles);
        cfg.get(c, "doRainParticles", doRainParticles).set(doRainParticles);
        cfg.get(c, "doSplashParticles", doSplashParticles).set(doSplashParticles);
        cfg.get(c, "doRippleParticles", doRippleParticles).set(doRippleParticles);
        cfg.get(c, "doStreakParticles", doStreakParticles).set(doStreakParticles);
        cfg.get(c, "doSnowParticles", doSnowParticles).set(doSnowParticles);
        cfg.get(c, "doSandParticles", doSandParticles).set(doSandParticles);
        cfg.get(c, "doShrubParticles", doShrubParticles).set(doShrubParticles);
        cfg.get(c, "doSceneFog", doSceneFog).set(doSceneFog);
        cfg.get(c, "doGroundFogParticles", doGroundFogParticles).set(doGroundFogParticles);
        cfg.get(c, "doRainSounds", doRainSounds).set(doRainSounds);
        cfg.get(c, "doSnowSounds", doSnowSounds).set(doSnowSounds);
        cfg.get(c, "doSandSounds", doSandSounds).set(doSandSounds);
    }

    private final Rain rain = new Rain();

    private final Snow snow = new Snow();

    private final Sand sand = new Sand();

    private final Shrub shrub = new Shrub();

    private final Fog fog = new Fog();

    private final GroundFog groundFog = new GroundFog();

    private final Glass glass = new Glass();

    public Rain rain() {
        return rain;
    }

    public Snow snow() {
        return snow;
    }

    public Sand sand() {
        return sand;
    }

    public Shrub shrub() {
        return shrub;
    }

    public Fog fog() {
        return fog;
    }

    public GroundFog groundFog() {
        return groundFog;
    }

    public Glass glass() {
        return glass;
    }

    /** Reads every value; missing keys are written with their defaults. */
    void loadAll(Configuration cfg) {
        load(cfg);
        rain.load(cfg);
        snow.load(cfg);
        sand.load(cfg);
        shrub.load(cfg);
        fog.load(cfg);
        groundFog.load(cfg);
        glass.load(cfg);
    }

    void saveAll(Configuration cfg) {
        save(cfg);
        rain.save(cfg);
        snow.save(cfg);
        sand.save(cfg);
        shrub.save(cfg);
        fog.save(cfg);
        groundFog.save(cfg);
        glass.save(cfg);
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** [rain] section. */
    public static final class Rain {

        static final int MIN_OPACITY = 0;
        static final int MAX_OPACITY = 100;
        static final int MAX_GLASS_DENSITY = 200;
        private static final int DEFAULT_DENSITY = 100;
        private static final int DEFAULT_GLASS_DENSITY = 100;
        private static final double DEFAULT_GRAVITY = 1.0;
        private static final double DEFAULT_WIND_STRENGTH = 0.05;
        private static final double DEFAULT_STORM_WIND_STRENGTH = 0.15;
        private static final int DEFAULT_OPACITY = 100;
        private static final int DEFAULT_SPLASH_DENSITY = 5;
        private static final double DEFAULT_SIZE = 2.0;
        private static final boolean DEFAULT_GRAIN_TRANSPARENCY = true;
        private static final boolean DEFAULT_WET_BLOCKS = true;

        /** Share of spawn attempts that become drops, percent. */
        int density = DEFAULT_DENSITY;
        int glassDensity = DEFAULT_GLASS_DENSITY;
        double gravity = DEFAULT_GRAVITY;
        double windStrength = DEFAULT_WIND_STRENGTH;
        double stormWindStrength = DEFAULT_STORM_WIND_STRENGTH;
        int opacity = DEFAULT_OPACITY;
        int splashDensity = DEFAULT_SPLASH_DENSITY;
        double size = DEFAULT_SIZE;
        /** Grainy rain line variants instead of one solid line. */
        boolean grainTransparency = DEFAULT_GRAIN_TRANSPARENCY;
        /** Drops run down rain-exposed block sides and drip from overhangs, like on glass but sparser. */
        boolean wetBlocks = DEFAULT_WET_BLOCKS;

        public int density() {
            return density;
        }

        public int glassDensity() {
            return glassDensity;
        }

        public double gravity() {
            return gravity;
        }

        public double windStrength() {
            return windStrength;
        }

        public double stormWindStrength() {
            return stormWindStrength;
        }

        public int opacity() {
            return opacity;
        }

        public int splashDensity() {
            return splashDensity;
        }

        public double size() {
            return size;
        }

        public boolean grainTransparency() {
            return grainTransparency;
        }

        public boolean wetBlocks() {
            return wetBlocks;
        }

        void load(Configuration cfg) {
            String c = "rain";
            density = cfg.get(c, "density", density).getInt();
            glassDensity = clamp(cfg.get(c, "glassDensity", glassDensity).getInt(), 0, MAX_GLASS_DENSITY);
            gravity = cfg.get(c, "gravity", gravity).getDouble();
            windStrength = cfg.get(c, "windStrength", windStrength).getDouble();
            stormWindStrength = cfg.get(c, "stormWindStrength", stormWindStrength).getDouble();
            opacity = clamp(cfg.get(c, "opacity", opacity).getInt(), MIN_OPACITY, MAX_OPACITY);
            splashDensity = cfg.get(c, "splashDensity", splashDensity).getInt();
            size = cfg.get(c, "size", size).getDouble();
            grainTransparency = cfg.get(c, "grainTransparency", grainTransparency).getBoolean();
            wetBlocks = cfg.get(c, "wetBlocks", wetBlocks,
                    "Rain drops on block sides and drips under overhangs.").getBoolean();
        }

        void save(Configuration cfg) {
            String c = "rain";
            cfg.get(c, "density", density).set(density);
            cfg.get(c, "glassDensity", glassDensity).set(glassDensity);
            cfg.get(c, "gravity", gravity).set(gravity);
            cfg.get(c, "windStrength", windStrength).set(windStrength);
            cfg.get(c, "stormWindStrength", stormWindStrength).set(stormWindStrength);
            cfg.get(c, "opacity", opacity).set(opacity);
            cfg.get(c, "splashDensity", splashDensity).set(splashDensity);
            cfg.get(c, "size", size).set(size);
            cfg.get(c, "grainTransparency", grainTransparency).set(grainTransparency);
            cfg.get(c, "wetBlocks", wetBlocks).set(wetBlocks);
        }
    }

    /** [snow] section. */
    public static final class Snow {

        static final int MIN_OPACITY = 0;
        static final int MAX_OPACITY = 100;
        private static final int DEFAULT_DENSITY = 40;
        private static final int DEFAULT_OPACITY = 85;
        private static final double DEFAULT_GRAVITY = 0.08;
        private static final double DEFAULT_ROTATION_AMOUNT = 0.03;
        private static final double DEFAULT_STORM_ROTATION_AMOUNT = 0.05;
        private static final double DEFAULT_WIND_STRENGTH = 0.15;
        private static final double DEFAULT_STORM_WIND_STRENGTH = 0.5;
        private static final double DEFAULT_SIZE = 0.4;

        int density = DEFAULT_DENSITY;
        int opacity = DEFAULT_OPACITY;
        double gravity = DEFAULT_GRAVITY;
        double rotationAmount = DEFAULT_ROTATION_AMOUNT;
        double stormRotationAmount = DEFAULT_STORM_ROTATION_AMOUNT;
        double windStrength = DEFAULT_WIND_STRENGTH;
        double stormWindStrength = DEFAULT_STORM_WIND_STRENGTH;
        /** Flake size: the quad is 2 x size blocks. */
        double size = DEFAULT_SIZE;

        public int density() {
            return density;
        }

        public int opacity() {
            return opacity;
        }

        public double gravity() {
            return gravity;
        }

        public double rotationAmount() {
            return rotationAmount;
        }

        public double stormRotationAmount() {
            return stormRotationAmount;
        }

        public double windStrength() {
            return windStrength;
        }

        public double stormWindStrength() {
            return stormWindStrength;
        }

        public double size() {
            return size;
        }

        void load(Configuration cfg) {
            String c = "snow";
            density = cfg.get(c, "density", density).getInt();
            opacity = clamp(cfg.get(c, "opacity", opacity).getInt(), MIN_OPACITY, MAX_OPACITY);
            gravity = cfg.get(c, "gravity", gravity).getDouble();
            rotationAmount = cfg.get(c, "rotationAmount", rotationAmount).getDouble();
            stormRotationAmount = cfg.get(c, "stormRotationAmount", stormRotationAmount).getDouble();
            windStrength = cfg.get(c, "windStrength", windStrength).getDouble();
            stormWindStrength = cfg.get(c, "stormWindStrength", stormWindStrength).getDouble();
            size = cfg.get(c, "size", size).getDouble();
        }

        void save(Configuration cfg) {
            String c = "snow";
            cfg.get(c, "density", density).set(density);
            cfg.get(c, "opacity", opacity).set(opacity);
            cfg.get(c, "gravity", gravity).set(gravity);
            cfg.get(c, "rotationAmount", rotationAmount).set(rotationAmount);
            cfg.get(c, "stormRotationAmount", stormRotationAmount).set(stormRotationAmount);
            cfg.get(c, "windStrength", windStrength).set(windStrength);
            cfg.get(c, "stormWindStrength", stormWindStrength).set(stormWindStrength);
            cfg.get(c, "size", size).set(size);
        }
    }

    /** [sand] section. */
    public static final class Sand {

        private static final int DEFAULT_DENSITY = 80;
        private static final double DEFAULT_GRAVITY = 0.2;
        private static final double DEFAULT_WIND_STRENGTH = 0.3;
        private static final double DEFAULT_WIND_MULTIPLIER = 1.0;
        private static final double DEFAULT_MOTE_SIZE = 0.15;
        private static final double DEFAULT_SIZE = 2.0;
        private static final boolean DEFAULT_SPAWN_ON_GROUND = true;

        int density = DEFAULT_DENSITY;
        double gravity = DEFAULT_GRAVITY;
        double windStrength = DEFAULT_WIND_STRENGTH;
        double windMultiplier = DEFAULT_WIND_MULTIPLIER;
        /** Half the rendered width of a desert dust mote. */
        double moteSize = DEFAULT_MOTE_SIZE;
        double size = DEFAULT_SIZE;
        boolean spawnOnGround = DEFAULT_SPAWN_ON_GROUND;

        public int density() {
            return density;
        }

        public double gravity() {
            return gravity;
        }

        public double windStrength() {
            return windStrength;
        }

        public double windMultiplier() {
            return windMultiplier;
        }

        public double moteSize() {
            return moteSize;
        }

        public double size() {
            return size;
        }

        public boolean spawnOnGround() {
            return spawnOnGround;
        }

        void load(Configuration cfg) {
            String c = "sand";
            density = cfg.get(c, "density", density).getInt();
            gravity = cfg.get(c, "gravity", gravity).getDouble();
            windStrength = cfg.get(c, "windStrength", windStrength).getDouble();
            windMultiplier = cfg.get(c, "windMultiplier", windMultiplier).getDouble();
            moteSize = cfg.get(c, "moteSize", moteSize).getDouble();
            size = cfg.get(c, "size", size).getDouble();
            spawnOnGround = cfg.get(c, "spawnOnGround", spawnOnGround).getBoolean();
        }

        void save(Configuration cfg) {
            String c = "sand";
            cfg.get(c, "density", density).set(density);
            cfg.get(c, "gravity", gravity).set(gravity);
            cfg.get(c, "windStrength", windStrength).set(windStrength);
            cfg.get(c, "windMultiplier", windMultiplier).set(windMultiplier);
            cfg.get(c, "moteSize", moteSize).set(moteSize);
            cfg.get(c, "size", size).set(size);
            cfg.get(c, "spawnOnGround", spawnOnGround).set(spawnOnGround);
        }
    }

    /** [shrub] section. */
    public static final class Shrub {

        private static final int DEFAULT_DENSITY = 2;
        private static final double DEFAULT_GRAVITY = 0.2;
        private static final double DEFAULT_WIND_MULTIPLIER = 1.0;
        private static final double DEFAULT_ROTATION_AMOUNT = 0.2;
        private static final double DEFAULT_BOUNCINESS = 0.2;

        int density = DEFAULT_DENSITY;
        double gravity = DEFAULT_GRAVITY;
        double windMultiplier = DEFAULT_WIND_MULTIPLIER;
        double rotationAmount = DEFAULT_ROTATION_AMOUNT;
        double bounciness = DEFAULT_BOUNCINESS;

        public int density() {
            return density;
        }

        public double gravity() {
            return gravity;
        }

        public double windMultiplier() {
            return windMultiplier;
        }

        public double rotationAmount() {
            return rotationAmount;
        }

        public double bounciness() {
            return bounciness;
        }

        void load(Configuration cfg) {
            String c = "shrub";
            density = cfg.get(c, "density", density).getInt();
            gravity = cfg.get(c, "gravity", gravity).getDouble();
            windMultiplier = cfg.get(c, "windMultiplier", windMultiplier).getDouble();
            rotationAmount = cfg.get(c, "rotationAmount", rotationAmount).getDouble();
            bounciness = cfg.get(c, "bounciness", bounciness).getDouble();
        }

        void save(Configuration cfg) {
            String c = "shrub";
            cfg.get(c, "density", density).set(density);
            cfg.get(c, "gravity", gravity).set(gravity);
            cfg.get(c, "windMultiplier", windMultiplier).set(windMultiplier);
            cfg.get(c, "rotationAmount", rotationAmount).set(rotationAmount);
            cfg.get(c, "bounciness", bounciness).set(bounciness);
        }
    }

    /** [fog] section. */
    public static final class Fog {

        private static final int DEFAULT_DENSITY = 20;
        private static final double DEFAULT_GRAVITY = 0.2;
        private static final double DEFAULT_WIND_MULTIPLIER = 1.0;
        private static final double DEFAULT_SIZE = 0.5;

        int density = DEFAULT_DENSITY;
        double gravity = DEFAULT_GRAVITY;
        double windMultiplier = DEFAULT_WIND_MULTIPLIER;
        double size = DEFAULT_SIZE;

        public int density() {
            return density;
        }

        public double gravity() {
            return gravity;
        }

        public double windMultiplier() {
            return windMultiplier;
        }

        public double size() {
            return size;
        }

        void load(Configuration cfg) {
            String c = "fog";
            density = cfg.get(c, "density", density).getInt();
            gravity = cfg.get(c, "gravity", gravity).getDouble();
            windMultiplier = cfg.get(c, "windMultiplier", windMultiplier).getDouble();
            size = cfg.get(c, "size", size).getDouble();
        }

        void save(Configuration cfg) {
            String c = "fog";
            cfg.get(c, "density", density).set(density);
            cfg.get(c, "gravity", gravity).set(gravity);
            cfg.get(c, "windMultiplier", windMultiplier).set(windMultiplier);
            cfg.get(c, "size", size).set(size);
        }
    }

    /** [groundfog] section. */
    public static final class GroundFog {
        public enum Lowlands { OFF, MIST, POOLS }

        Lowlands lowlands = Lowlands.MIST;
        int upperHeight = 18;
        int upperDensity = 45;
        boolean distant = true;

        public int upperHeight() { return upperHeight; }
        public int upperDensity() { return upperDensity; }
        public boolean distant() { return distant; }

        public Lowlands lowlands() {
            return lowlands;
        }

        private static final int DEFAULT_DENSITY = 20;
        private static final int DEFAULT_SPAWN_HEIGHT = 64;
        private static final double DEFAULT_SIZE = 8.0;

        int density = DEFAULT_DENSITY;
        int spawnHeight = DEFAULT_SPAWN_HEIGHT;
        double size = DEFAULT_SIZE;

        public int density() {
            return density;
        }

        public int spawnHeight() {
            return spawnHeight;
        }

        public double size() {
            return size;
        }

        void load(Configuration cfg) {
            String c = "groundfog";
            try {
                lowlands = Lowlands.valueOf(cfg.get(c, "lowlands", lowlands.name(), "OFF, MIST, POOLS").getString());
            } catch (IllegalArgumentException ignored) {
                lowlands = Lowlands.MIST;
            }
            upperHeight = clamp(cfg.get(c, "upperHeight", upperHeight).getInt(), 6, 48);
            upperDensity = clamp(cfg.get(c, "upperDensity", upperDensity).getInt(), 0, 100);
            distant = cfg.get(c, "distant", distant).getBoolean();
            density = cfg.get(c, "density", density).getInt();
            spawnHeight = cfg.get(c, "spawnHeight", spawnHeight).getInt();
            size = cfg.get(c, "size", size).getDouble();
        }

        void save(Configuration cfg) {
            String c = "groundfog";
            cfg.get(c, "lowlands", lowlands.name()).set(lowlands.name());
            cfg.get(c, "upperHeight", upperHeight).set(upperHeight);
            cfg.get(c, "upperDensity", upperDensity).set(upperDensity);
            cfg.get(c, "distant", distant).set(distant);
            cfg.get(c, "density", density).set(density);
            cfg.get(c, "spawnHeight", spawnHeight).set(spawnHeight);
            cfg.get(c, "size", size).set(size);
        }
    }

    /** [glass] section: how glass blocks are drawn. Changing it rebuilds the chunk meshes. */
    public static final class Glass {

        private static final boolean DEFAULT_ORNAMENT = true;

        /** Opacity of the outer and inner glass surfaces. */
        GlassOpacity opacity = GlassOpacity.DEFAULT;
        /** Keep the one-pixel frame around a connected window fully opaque. */
        boolean ornament = DEFAULT_ORNAMENT;

        public GlassOpacity opacity() {
            return opacity;
        }

        public boolean ornament() {
            return ornament;
        }

        void load(Configuration cfg) {
            String c = "glass";
            opacity = GlassOpacity.parse(cfg.get(c, "opacity", opacity.name(),
                    "Outer and inner surface opacity: FULL_FULL [1 1], FULL_THREE_QUARTERS [1 .75], "
                            + "FULL_HALF [1 .5], HALF_HALF [.5 .5], HALF_FULL [.5 1], THREE_QUARTERS_FULL [.75 1]")
                    .getString());
            ornament = cfg.get(c, "ornament", ornament, "Opaque one-pixel frame around connected glass.")
                    .getBoolean();
        }

        void save(Configuration cfg) {
            String c = "glass";
            cfg.get(c, "opacity", opacity.name()).set(opacity.name());
            cfg.get(c, "ornament", ornament).set(ornament);
        }
    }
}
