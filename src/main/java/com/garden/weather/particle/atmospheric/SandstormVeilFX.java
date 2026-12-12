package com.garden.weather.particle.atmospheric;

import com.garden.weather.client.wind.WindVector;
import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.fog.HazeDensity;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.Rgb;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.Random;

/**
 * Airborne sandstorm veil: a soft billboarded dust layer around the player.
 * It closes the view a little without becoming a glowing night-time cloud.
 */
@SideOnly(Side.CLIENT)
public final class SandstormVeilFX extends Particle {

    /** The dithered fog mask is soft, so the veil needs a large footprint. */
    private static final float SIZE_BASE = 2.00f;
    private static final float SIZE_SPREAD = 1.50f;
    private static final int AGE_BASE = 70;
    private static final int AGE_SPREAD = 50;
    private static final float ALPHA_BASE = 0.15f;
    private static final float ALPHA_SPREAD = 0.08f;
    private static final double VERTICAL_JITTER = 0.01;
    private static final double CENTERED = 0.5;
    /** The veil lags behind the motes: share of the sand wind it follows. */
    private static final double WIND_SHARE = 0.70;
    private static final float ROLL_SPEED_BASE = 0.004f;
    private static final float ROLL_SPEED_SPREAD = 0.006f;

    /** Colour = floor + surface map colour x gain, per channel: muted, warm. */
    private static final float RED_FLOOR = 0.30f, RED_GAIN = 0.40f;
    private static final float GREEN_FLOOR = 0.27f, GREEN_GAIN = 0.38f;
    private static final float BLUE_FLOOR = 0.17f, BLUE_GAIN = 0.26f;

    /** Distance shading: from NEAR blocks to max(MIN_FAR, radius x FAR_RADII). */
    private static final float NEAR = 2.0f;
    private static final float MIN_FAR = 10.0f;
    private static final float FAR_RADII = 0.90f;
    private static final float NEAR_SHADE = 0.96f, FAR_SHADE = 0.34f;
    private static final float NEAR_ALPHA = 0.96f, FAR_ALPHA = 0.55f;
    private static final float NEAR_SIZE = 1.14f, FAR_SIZE = 0.92f;

    private final float rollSpeed;

    public SandstormVeilFX(ParticleEnvironment env, double x, double y, double z) {
        super(env, x, y, z, SIZE_BASE + env.random().nextFloat() * SIZE_SPREAD);
        Random random = env.random();
        this.maxAge = AGE_BASE + random.nextInt(AGE_SPREAD);
        this.targetAlpha = (ALPHA_BASE + random.nextFloat() * ALPHA_SPREAD) * HazeDensity.of(env.world());
        this.motionY = (random.nextDouble() - CENTERED) * VERTICAL_JITTER;
        WindVector wind = env.wind().sample(x, z,
                (float) (settings.sand().windStrength() * settings.sand().windMultiplier() * WIND_SHARE));
        this.motionX = wind.x();
        this.motionZ = wind.z();
        this.rollSpeed = ROLL_SPEED_BASE + random.nextFloat() * ROLL_SPEED_SPREAD;
        this.sprite = env.sprites().fog().first();

        int color = env.surfaceColor(floor(x), floor(z));
        setColor(RED_FLOOR + Rgb.red(color) * RED_GAIN,
                GREEN_FLOOR + Rgb.green(color) * GREEN_GAIN,
                BLUE_FLOOR + Rgb.blue(color) * BLUE_GAIN);
    }

    @Override
    public ParticleKind kind() {
        return ParticleKind.SAND;
    }

    @Override
    protected boolean fadesOnBiomeChange() {
        return false;
    }

    @Override
    protected void checkRange() {
        if (distanceSq() > square(reach.veil())) fadingOut = true;
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        float t = distanceFactor(frame, NEAR, Math.max(MIN_FAR, settings.particleRadius() * FAR_RADII));
        if (!beginQuad(quads, lerp(NEAR_SHADE, FAR_SHADE, t), lerp(NEAR_ALPHA, FAR_ALPHA, t))) return;
        float size = scale * lerp(NEAR_SIZE, FAR_SIZE, t);
        quads.billboard(relX(frame), relY(frame), relZ(frame), size, size, age * rollSpeed, sprite);
    }

    @Override
    protected boolean fadesUnderRoof() {
        return true;
    }
}
