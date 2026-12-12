package com.garden.weather.particle.dust;

import com.garden.weather.client.wind.WindVector;
import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.Rgb;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.Random;

/** Small sandstorm mote tinted with the colour of the surface it was lifted from. */
@SideOnly(Side.CLIENT)
public class DustMoteFX extends Particle {

    private static final double MIN_MOTE_SIZE = 0.10;
    private static final double SIZE_VARIATION_BASE = 0.65;
    private static final double SIZE_VARIATION_SPREAD = 0.70;
    private static final int MAX_AGE = 200;
    private static final float ALPHA_BASE = 0.40f;
    private static final float ALPHA_SPREAD = 0.22f;
    private static final double GROUND_LIFT = 0.10;
    /** Config gravity scaled to a per-tick fall speed. */
    private static final double FALL_SCALE = 0.04;
    /** Upward nudge while the mote is below the surface. */
    private static final double SURFACE_PUSH = 0.01;
    private static final double AIR_DRAG = 0.98;

    /** Pushes the greyscale dust texture into a warm sand palette. */
    private static final float RED_FLOOR = 0.34f, RED_GAIN = 0.58f;
    private static final float GREEN_FLOOR = 0.29f, GREEN_GAIN = 0.56f;
    private static final float BLUE_FLOOR = 0.17f, BLUE_GAIN = 0.42f;

    private static final float NEAR = 2.0f;
    private static final float MIN_FAR = 14.0f;
    private static final float FAR_RADII = 0.95f;
    private static final float NEAR_SHADE = 1.18f, FAR_SHADE = 0.56f;
    private static final float NEAR_ALPHA = 1.08f, FAR_ALPHA = 0.52f;
    private static final float NEAR_SIZE = 1.10f, FAR_SIZE = 0.85f;
    private static final float NO_ROLL = 0.0f;

    public DustMoteFX(ParticleEnvironment env, double x, double y, double z) {
        super(env, x, y, z, (float) (Math.max(MIN_MOTE_SIZE, env.settings().sand().moteSize())
                * (SIZE_VARIATION_BASE + env.random().nextDouble() * SIZE_VARIATION_SPREAD)));
        Random random = env.random();
        this.maxAge = MAX_AGE;
        this.targetAlpha = ALPHA_BASE + random.nextFloat() * ALPHA_SPREAD;
        WindVector wind = env.wind().sample(x, z, (float) (settings.sand().windStrength() * settings.sand().windMultiplier()));
        this.motionX = wind.x();
        this.motionZ = wind.z();
        this.motionY = settings.sand().spawnOnGround() ? GROUND_LIFT : fallSpeed();
        this.sprite = env.sprites().dust().first();

        int color = env.surfaceColor(floor(x), floor(z));
        setColor(RED_FLOOR + Rgb.red(color) * RED_GAIN,
                GREEN_FLOOR + Rgb.green(color) * GREEN_GAIN,
                BLUE_FLOOR + Rgb.blue(color) * BLUE_GAIN);
    }

    private double fallSpeed() {
        return -settings.sand().gravity() * FALL_SCALE;
    }

    @Override
    public ParticleKind kind() {
        return ParticleKind.SAND;
    }

    @Override
    public void update() {
        super.update();
        if (isDead()) return;
        if (belowSurface(0.0)) {
            motionY = SURFACE_PUSH;
        } else {
            motionY = fallSpeed();
            motionX *= AIR_DRAG;
            motionZ *= AIR_DRAG;
        }
    }

    /** True when the point {@code depth} blocks under the particle is inside the terrain. */
    protected final boolean belowSurface(double depth) {
        int surface = env.view().surface(floor(x), floor(z));
        return surface >= 0 && y - depth < surface;
    }

    /**
     * Sand is advected far horizontally; the normal weather radius would
     * delete the leeward half of the storm once it passes the camera.
     */
    @Override
    protected void checkRange() {
        if (horizontalDistanceSq() > square(reach.sandTransport())) fadingOut = true;
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        float t = distanceFactor(frame, NEAR, Math.max(MIN_FAR, settings.particleRadius() * FAR_RADII));
        if (!beginQuad(quads, lerp(NEAR_SHADE, FAR_SHADE, t), lerp(NEAR_ALPHA, FAR_ALPHA, t))) return;
        float size = scale * lerp(NEAR_SIZE, FAR_SIZE, t);
        quads.billboard(relX(frame), relY(frame), relZ(frame), size, size, NO_ROLL, sprite);
    }
}
