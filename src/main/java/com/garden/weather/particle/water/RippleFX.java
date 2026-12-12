package com.garden.weather.particle.water;

import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Expanding ring on a water surface; animated through the ripple frames. */
@SideOnly(Side.CLIENT)
public class RippleFX extends Particle {

    private static final float DEFAULT_SCALE = 0.25f;
    private static final float MIN_SCALE = 0.12f;
    /** Snapped to the 1/16 texel grid as in the original, centred in the texel. */
    private static final double TEXEL_GRID = 16.0;
    private static final double TEXEL_CENTER = 0.5 / TEXEL_GRID;
    private static final int MAX_AGE = 9;
    private static final float START_ALPHA = 0.3f;
    private static final float ALPHA_GAIN = 0.7f;
    private static final float NO_ROLL = 0.0f;

    public RippleFX(ParticleEnvironment env, double x, double y, double z) {
        this(env, x, y, z, DEFAULT_SCALE);
    }

    public RippleFX(ParticleEnvironment env, double x, double y, double z, float scale) {
        super(env, snap(x), y, snap(z), Math.max(MIN_SCALE, scale));
        this.maxAge = MAX_AGE;
        this.alpha = START_ALPHA;
        this.sprite = env.sprites().ripples().first();
        // Ripples take the colour of the water group, not plain white.
        env.waterTint().apply(this, x, z);
    }

    private static double snap(double coordinate) {
        return Math.floor(coordinate * TEXEL_GRID) / TEXEL_GRID + TEXEL_CENTER;
    }

    @Override
    public void update() {
        if (!beginTick()) return;
        sprite = env.sprites().ripples().get(age);
        alpha = START_ALPHA + age / (float) MAX_AGE * ALPHA_GAIN;
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        if (!beginQuad(quads, 1.0f)) return;
        quads.flat(relX(frame), relY(frame), relZ(frame), scale, scale, NO_ROLL, sprite);
    }
}
