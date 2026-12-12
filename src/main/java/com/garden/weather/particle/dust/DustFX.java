package com.garden.weather.particle.dust;

import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.Random;

/** Large dust puff: the middle layer of the storm, softer and darker than near motes. */
@SideOnly(Side.CLIENT)
public class DustFX extends DustMoteFX {

    private static final double MIN_SIZE = 0.90;
    private static final double CONFIG_SIZE_SHARE = 0.85;
    private static final float SIZE_SPREAD = 0.70f;
    private static final int AGE_BASE = 120;
    private static final int AGE_SPREAD = 30;
    private static final float ALPHA_BASE = 0.16f;
    private static final float ALPHA_SPREAD = 0.10f;
    private static final double GROUND_LIFT = 0.08;
    private static final double AIRBORNE_LIFT_OFFSET = 0.1;
    /** Bounces once its centre is this close to the surface. */
    private static final double GROUND_PROBE = 0.5;
    private static final double SURFACE_PUSH = 0.01;

    private static final float NEAR = 3.0f;
    private static final float MIN_FAR = 18.0f;
    private static final float FAR_RADII = 1.05f;
    private static final float NEAR_SHADE = 0.98f, FAR_SHADE = 0.42f;
    private static final float NEAR_ALPHA = 0.92f, FAR_ALPHA = 0.36f;
    private static final float NEAR_SIZE = 1.12f, FAR_SIZE = 0.92f;
    /** Slow breathing of the puff size: sin(age / period), shifted and halved. */
    private static final double BOB_PERIOD = 20.0;
    private static final float BOB_OFFSET = 1.5f;
    private static final float BOB_SCALE = 0.5f;
    private static final float ROLL_PER_TICK = 0.0025f;

    public DustFX(ParticleEnvironment env, double x, double y, double z) {
        super(env, x, y, z);
        Random random = env.random();
        this.scale = (float) Math.max(MIN_SIZE, settings.sand().size() * CONFIG_SIZE_SHARE)
                + random.nextFloat() * SIZE_SPREAD;
        this.maxAge = AGE_BASE + random.nextInt(AGE_SPREAD);
        this.targetAlpha = ALPHA_BASE + random.nextFloat() * ALPHA_SPREAD;
        this.motionY = settings.sand().spawnOnGround() ? GROUND_LIFT : settings.sand().gravity() - AIRBORNE_LIFT_OFFSET;
    }

    @Override
    public void update() {
        super.update();
        if (isDead()) return;
        if (belowSurface(GROUND_PROBE)) motionY = SURFACE_PUSH;
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        float t = distanceFactor(frame, NEAR, Math.max(MIN_FAR, settings.particleRadius() * FAR_RADII));
        if (!beginQuad(quads, lerp(NEAR_SHADE, FAR_SHADE, t), lerp(NEAR_ALPHA, FAR_ALPHA, t))) return;
        float bob = (float) (Math.sin(age / BOB_PERIOD) + BOB_OFFSET) * BOB_SCALE;
        float size = scale * bob * lerp(NEAR_SIZE, FAR_SIZE, t);
        quads.billboard(relX(frame), relY(frame), relZ(frame), size, size, age * ROLL_PER_TICK, sprite);
    }

    @Override
    protected boolean fadesUnderRoof() {
        return true;
    }
}
