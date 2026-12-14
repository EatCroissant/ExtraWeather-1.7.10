package com.garden.weather.particle.fog;

import com.garden.weather.client.wind.WindVector;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.Rgb;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.Random;

/** Reference-style desert haze: a horizontal ground-fog quad hugging the surface, tinted by it. */
@SideOnly(Side.CLIENT)
public final class DesertGroundFogFX extends GroundFogFX {

    private static final float SCALE = 3.5f;
    private static final int MAX_AGE = 140;
    private static final float ALPHA_BASE = 0.14f;
    private static final float ALPHA_SPREAD = 0.08f;
    private static final double WIND_SHARE = 0.55;
    /** Hovers this high above the surface, plus a per-particle jitter chosen once. */
    private static final double HOVER_BASE = 0.08;
    private static final double HOVER_SPREAD = 0.16;

    private static final float RED_FLOOR = 0.36f, RED_GAIN = 0.40f;
    private static final float GREEN_FLOOR = 0.32f, GREEN_GAIN = 0.38f;
    private static final float BLUE_FLOOR = 0.20f, BLUE_GAIN = 0.28f;

    private static final float NEAR = 4.0f;
    private static final float MIN_FAR = 22.0f;
    private static final float FAR_RADII = 1.2f;
    private static final float NEAR_SHADE = 0.96f, FAR_SHADE = 0.46f;
    private static final float NEAR_ALPHA = 0.95f, FAR_ALPHA = 0.58f;
    private static final float ROLL_PER_TICK = 0.0015f;

    private final double hover;

    public DesertGroundFogFX(ParticleEnvironment env, double x, double y, double z) {
        super(env, x, y, z, SCALE);
        Random random = env.random();
        this.maxAge = MAX_AGE;
        this.targetAlpha = (ALPHA_BASE + random.nextFloat() * ALPHA_SPREAD) * HazeDensity.of(env.world());
        WindVector wind = env.wind().sample(x, z,
                (float) (settings.sand().windStrength() * settings.sand().windMultiplier() * WIND_SHARE));
        this.motionX = wind.x();
        this.motionY = 0.0;
        this.motionZ = wind.z();
        this.hover = HOVER_BASE + random.nextDouble() * HOVER_SPREAD;
        followSurface();
        prevY = y;
    }

    @Override
    public void update() {
        super.update();
        if (isDead()) return;
        int bx = floor(x), bz = floor(z);
        if (env.view().isLiquidSurface(bx, bz)) {
            fadingOut = true;
            return;
        }
        followSurface();
    }

    /** Snaps to the surface and takes its colour; both come from the snapshot. */
    private void followSurface() {
        int bx = floor(x), bz = floor(z);
        int surface = env.view().surface(bx, bz);
        if (surface >= 0) y = surface + hover;
        int color = env.surfaceColor(bx, bz);
        setColor(RED_FLOOR + Rgb.red(color) * RED_GAIN,
                GREEN_FLOOR + Rgb.green(color) * GREEN_GAIN,
                BLUE_FLOOR + Rgb.blue(color) * BLUE_GAIN);
    }

    @Override
    protected void checkRange() {
        if (horizontalDistanceSq() > square(reach.sandTransport())) kill();
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        float t = distanceFactor(frame, NEAR, Math.max(MIN_FAR, settings.particleRadius() * FAR_RADII));
        if (!beginQuad(quads, lerp(NEAR_SHADE, FAR_SHADE, t), groundVisibility(frame) * lerp(NEAR_ALPHA, FAR_ALPHA, t))) return;
        quads.flat(relX(frame), relY(frame), relZ(frame), scale, scale, age * ROLL_PER_TICK, sprite);
    }

    @Override
    protected boolean fadesUnderRoof() {
        return true;
    }
}
