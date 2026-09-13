package com.garden.weather;

import java.io.File;
import net.minecraftforge.common.config.Configuration;

public final class ModConfig {
    private static Configuration configuration;
    // general
    public static int maxParticleAmount = 1500;
    public static int particleDensity = 100;
    public static int particleStormDensity = 200;
    public static int particleRadius = 25;
    public static boolean renderVanillaWeather = false;
    public static boolean tickVanillaWeather = false;
    public static boolean biomeTint = true;
    public static int tintMix = 50;
    public static boolean spawnAboveClouds = false;
    public static int cloudHeight = 191;
    public static boolean alwaysRaining = false;
    public static boolean yLevelWindAdjustment = true;
    public static boolean compactOptions = true;

    // toggles
    public static boolean doRainParticles = true;
    public static boolean doSplashParticles = true;
    public static boolean doSmokeParticles = true;
    public static boolean doRippleParticles = true;
    public static boolean doStreakParticles = true;
    public static boolean doSnowParticles = true;
    public static boolean doSandParticles = true;
    public static boolean doShrubParticles = true;
    public static boolean doFogParticles = false;
    public static boolean doGroundFogParticles = true;
    public static boolean doRainSounds = true;
    public static boolean doSnowSounds = true;
    public static boolean doSandSounds = true;

    public static final class Rain {
        public static int density = 100;
        public static double gravity = 1.0;
        public static double windStrength = 0.05;
        public static double stormWindStrength = 0.15;
        public static int opacity = 100;
        public static int splashDensity = 5;
        public static double size = 2.0;
        public static boolean grainTransparency = true;
    }

    public static final class Snow {
        public static int density = 40;
        public static int opacity = 85;
        public static double gravity = 0.08;
        public static double rotationAmount = 0.03;
        public static double stormRotationAmount = 0.05;
        public static double windStrength = 0.15;
        public static double stormWindStrength = 0.5;
        /** визуальный размер хлопья: квад = 2×size блоков */
        public static double size = 0.4;
    }

    public static final class Sand {
        public static int density = 80;
        public static double gravity = 0.2;
        public static double windStrength = 0.3;
        public static double windMultiplier = 1.0;
        // New desert path: particleScale is half the rendered quad width.
        public static double moteSize = 0.15;
        public static double size = 2.0;
        public static boolean spawnOnGround = true;
    }

    public static final class Shrub {
        public static int density = 2;
        public static double gravity = 0.2;
        public static double windMultiplier = 1.0;
        public static double rotationAmount = 0.2;
        public static double bounciness = 0.2;
    }

    public static final class Ripple {
        public static int resolution = 16;
        public static boolean useResourcepackResolution = true;
    }

    public static final class Fog {
        public static int density = 20;
        public static double gravity = 0.2;
        // Kept for the existing generic fog motion path. Default 1.0 means
        // no behavior change; without the field the client cannot compile.
        public static double windMultiplier = 1.0;
        public static double size = 0.5;
    }

    public static final class GroundFog {
        public static int density = 20;
        public static int spawnHeight = 64;
        public static double size = 8.0;
    }

    public static void load(File file) {
        Configuration cfg = new Configuration(file);
        configuration = cfg;
        cfg.load();
        String c = "general";
        maxParticleAmount = cfg.get(c, "maxParticleAmount", maxParticleAmount).getInt();
        particleDensity = cfg.get(c, "particleDensity", particleDensity).getInt();
        particleStormDensity = cfg.get(c, "particleStormDensity", particleStormDensity).getInt();
        particleRadius = cfg.get(c, "particleRadius", particleRadius).getInt();
        renderVanillaWeather = cfg.get(c, "renderVanillaWeather", renderVanillaWeather).getBoolean();
        tickVanillaWeather = cfg.get(c, "tickVanillaWeather", tickVanillaWeather).getBoolean();
        biomeTint = cfg.get(c, "biomeTint", biomeTint).getBoolean();
        tintMix = clamp(cfg.get(c, "tintMix", tintMix).getInt(), 0, 100);
        spawnAboveClouds = cfg.get(c, "spawnAboveClouds", spawnAboveClouds).getBoolean();
        cloudHeight = cfg.get(c, "cloudHeight", cloudHeight).getInt();
        alwaysRaining = cfg.get(c, "alwaysRaining", alwaysRaining).getBoolean();
        yLevelWindAdjustment = cfg.get(c, "yLevelWindAdjustment", yLevelWindAdjustment).getBoolean();
        compactOptions = cfg.get(c, "compactOptions", compactOptions).getBoolean();

        doRainParticles = cfg.get(c, "doRainParticles", doRainParticles).getBoolean();
        doSplashParticles = cfg.get(c, "doSplashParticles", doSplashParticles).getBoolean();
        doSmokeParticles = cfg.get(c, "doSmokeParticles", doSmokeParticles).getBoolean();
        doRippleParticles = cfg.get(c, "doRippleParticles", doRippleParticles).getBoolean();
        doStreakParticles = cfg.get(c, "doStreakParticles", doStreakParticles).getBoolean();
        doSnowParticles = cfg.get(c, "doSnowParticles", doSnowParticles).getBoolean();
        doSandParticles = cfg.get(c, "doSandParticles", doSandParticles).getBoolean();
        doShrubParticles = cfg.get(c, "doShrubParticles", doShrubParticles).getBoolean();
        doFogParticles = cfg.get(c, "doFogParticles", doFogParticles).getBoolean();
        doGroundFogParticles = cfg.get(c, "doGroundFogParticles", doGroundFogParticles).getBoolean();
        doRainSounds = cfg.get(c, "doRainSounds", doRainSounds).getBoolean();
        doSnowSounds = cfg.get(c, "doSnowSounds", doSnowSounds).getBoolean();
        doSandSounds = cfg.get(c, "doSandSounds", doSandSounds).getBoolean();

        c = "rain";
        Rain.density = cfg.get(c, "density", Rain.density).getInt();
        Rain.gravity = cfg.get(c, "gravity", Rain.gravity).getDouble();
        Rain.windStrength = cfg.get(c, "windStrength", Rain.windStrength).getDouble();
        Rain.stormWindStrength = cfg.get(c, "stormWindStrength", Rain.stormWindStrength).getDouble();
        Rain.opacity = clamp(cfg.get(c, "opacity", Rain.opacity).getInt(), 0, 100);
        Rain.splashDensity = cfg.get(c, "splashDensity", Rain.splashDensity).getInt();
        Rain.size = cfg.get(c, "size", Rain.size).getDouble();
        Rain.grainTransparency = cfg.get(c, "grainTransparency", Rain.grainTransparency).getBoolean();

        c = "snow";
        Snow.density = cfg.get(c, "density", Snow.density).getInt();
        Snow.opacity = clamp(cfg.get(c, "opacity", Snow.opacity).getInt(), 0, 100);
        Snow.gravity = cfg.get(c, "gravity", Snow.gravity).getDouble();
        Snow.rotationAmount = cfg.get(c, "rotationAmount", Snow.rotationAmount).getDouble();
        Snow.stormRotationAmount = cfg.get(c, "stormRotationAmount", Snow.stormRotationAmount).getDouble();
        Snow.windStrength = cfg.get(c, "windStrength", Snow.windStrength).getDouble();
        Snow.stormWindStrength = cfg.get(c, "stormWindStrength", Snow.stormWindStrength).getDouble();
        Snow.size = cfg.get(c, "size", Snow.size).getDouble();

        c = "sand";
        Sand.density = cfg.get(c, "density", Sand.density).getInt();
        Sand.gravity = cfg.get(c, "gravity", Sand.gravity).getDouble();
        Sand.windStrength = cfg.get(c, "windStrength", Sand.windStrength).getDouble();
        Sand.windMultiplier = cfg.get(c, "windMultiplier", Sand.windMultiplier).getDouble();
        Sand.moteSize = cfg.get(c, "moteSize", Sand.moteSize).getDouble();
        Sand.size = cfg.get(c, "size", Sand.size).getDouble();
        Sand.spawnOnGround = cfg.get(c, "spawnOnGround", Sand.spawnOnGround).getBoolean();

        c = "shrub";
        Shrub.density = cfg.get(c, "density", Shrub.density).getInt();
        Shrub.gravity = cfg.get(c, "gravity", Shrub.gravity).getDouble();
        Shrub.windMultiplier = cfg.get(c, "windMultiplier", Shrub.windMultiplier).getDouble();
        Shrub.rotationAmount = cfg.get(c, "rotationAmount", Shrub.rotationAmount).getDouble();
        Shrub.bounciness = cfg.get(c, "bounciness", Shrub.bounciness).getDouble();

        c = "ripple";
        Ripple.resolution = clamp(cfg.get(c, "resolution", Ripple.resolution).getInt(), 4, 256);
        Ripple.useResourcepackResolution = cfg.get(c, "useResourcepackResolution", Ripple.useResourcepackResolution).getBoolean();

        c = "fog";
        Fog.density = cfg.get(c, "density", Fog.density).getInt();
        Fog.gravity = cfg.get(c, "gravity", Fog.gravity).getDouble();
        Fog.windMultiplier = cfg.get(c, "windMultiplier", Fog.windMultiplier).getDouble();
        Fog.size = cfg.get(c, "size", Fog.size).getDouble();

        c = "groundfog";
        GroundFog.density = cfg.get(c, "density", GroundFog.density).getInt();
        GroundFog.spawnHeight = cfg.get(c, "spawnHeight", GroundFog.spawnHeight).getInt();
        GroundFog.size = cfg.get(c, "size", GroundFog.size).getDouble();

        if (cfg.hasChanged()) cfg.save();
    }

    public static void save() {
        if (configuration == null) return;
        configuration.get("general", "particleRadius", particleRadius)
                .set(particleRadius);
        configuration.get("general", "maxParticleAmount", maxParticleAmount)
                .set(maxParticleAmount);
        configuration.get("general", "biomeTint", biomeTint).set(biomeTint);
        configuration.get("general", "tintMix", tintMix).set(tintMix);
        configuration.get("general", "compactOptions", compactOptions)
                .set(compactOptions);
        configuration.get("rain", "density", Rain.density).set(Rain.density);
        configuration.get("rain", "grainTransparency", Rain.grainTransparency)
                .set(Rain.grainTransparency);
        configuration.get("rain", "opacity", Rain.opacity).set(Rain.opacity);
        configuration.get("rain", "gravity", Rain.gravity).set(Rain.gravity);
        configuration.get("rain", "splashDensity", Rain.splashDensity)
                .set(Rain.splashDensity);
        configuration.get("rain", "size", Rain.size).set(Rain.size);
        configuration.get("snow", "density", Snow.density).set(Snow.density);
        configuration.get("snow", "opacity", Snow.opacity).set(Snow.opacity);
        configuration.get("snow", "size", Snow.size).set(Snow.size);
        configuration.get("sand", "density", Sand.density).set(Sand.density);
        configuration.get("sand", "windMultiplier", Sand.windMultiplier)
                .set(Sand.windMultiplier);
        configuration.get("fog", "density", Fog.density).set(Fog.density);
        configuration.get("groundfog", "density", GroundFog.density)
                .set(GroundFog.density);
        configuration.get("groundfog", "size", GroundFog.size)
                .set(GroundFog.size);
        configuration.save();
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private ModConfig() {}
}
