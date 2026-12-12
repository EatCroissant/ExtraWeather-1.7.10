package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Every sprite set the weather particles draw with, resolved once from the
 * atlas. Particles reach it through their environment instead of static
 * constants, so a rebuilt atlas or a test fake is just another instance.
 */
@SideOnly(Side.CLIENT)
public final class WeatherSprites {

    private final SpriteSet dust;
    private final SpriteSet fog;
    private final SpriteSet groundFog;
    private final SpriteSet streak;
    private final SpriteSet rainLine;
    private final SpriteSet grainyRain;
    private final SpriteSet snowFlakes;
    private final SpriteSet ripples;
    private final SpriteSet drops;

    public WeatherSprites(SpriteSource source) {
        this.dust = SpriteSet.single(source, AtlasFrames.DUST);
        this.fog = SpriteSet.single(source, AtlasFrames.FOG);
        this.groundFog = SpriteSet.single(source, AtlasFrames.GROUND_FOG);
        this.streak = SpriteSet.single(source, AtlasFrames.STREAK);
        this.rainLine = SpriteSet.single(source, AtlasFrames.RAIN);
        this.grainyRain = SpriteSet.numbered(source, AtlasFrames.RAIN, AtlasFrames.RAIN_VARIANTS);
        this.snowFlakes = SpriteSet.numbered(source, AtlasFrames.SNOW, AtlasFrames.SNOW_FLAKES);
        this.ripples = SpriteSet.numbered(source, AtlasFrames.RIPPLE, AtlasFrames.RIPPLE_FRAMES);
        this.drops = SpriteSet.numbered(source, AtlasFrames.DROP, AtlasFrames.DROP_VARIANTS);
    }

    public SpriteSet dust() {
        return dust;
    }

    public SpriteSet fog() {
        return fog;
    }

    public SpriteSet groundFog() {
        return groundFog;
    }

    public SpriteSet streak() {
        return streak;
    }

    public SpriteSet rainLine() {
        return rainLine;
    }

    public SpriteSet grainyRain() {
        return grainyRain;
    }

    public SpriteSet snowFlakes() {
        return snowFlakes;
    }

    public SpriteSet ripples() {
        return ripples;
    }

    public SpriteSet drops() {
        return drops;
    }
}
