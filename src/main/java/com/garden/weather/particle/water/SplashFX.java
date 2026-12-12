package com.garden.weather.particle.water;

import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;

import java.util.Random;

/**
 * Droplet thrown up by a raindrop or an entity hitting water. Short-lived
 * and spawned anywhere (indoor pools too), so it checks the real blocks.
 */
@SideOnly(Side.CLIENT)
public class SplashFX extends Particle {

    private static final float NO_DRIFT = 0.0f;
    private static final float NORMAL = 1.0f;

    private static final float SIZE_BASE = 0.045f;
    private static final float SIZE_SPREAD = 0.035f;
    private static final float MIN_SIZE_MULTIPLIER = 0.65f;
    private static final float MIN_IMPULSE = 0.55f;
    private static final float MAX_IMPULSE = 2.5f;
    private static final int AGE_BASE = 7;
    private static final int AGE_SPREAD = 5;
    /** Stronger impacts live this many ticks longer per unit of impulse above 1. */
    private static final float AGE_PER_IMPULSE = 2.0f;
    private static final float ALPHA_BASE = 0.72f;
    private static final float ALPHA_SPREAD = 0.23f;
    private static final float START_ALPHA = 0.42f;
    private static final double FULL_TURN = Math.PI * 2.0;
    private static final double SPEED_BASE = 0.035;
    private static final double SPEED_SPREAD = 0.075;
    /** Share of the rain wind or body motion carried into the droplet. */
    private static final double DRIFT_SHARE = 0.08;
    private static final double LIFT_BASE = 0.095;
    private static final double LIFT_SPREAD = 0.085;
    private static final int ROLL_STEPS = 4;
    private static final float ROLL_STEP = (float) (Math.PI * 0.5);
    /** Keeps the biome identity but avoids electric-blue glowing splashes. */
    private static final float RED_FLOOR = 0.56f, RED_GAIN = 0.44f;
    private static final float GREEN_FLOOR = 0.58f, GREEN_GAIN = 0.42f;
    private static final float BLUE_FLOOR = 0.64f, BLUE_GAIN = 0.36f;

    private static final double GRAVITY = 0.038;
    private static final double HORIZONTAL_DRAG = 0.90;
    private static final double VERTICAL_DRAG = 0.96;
    /** A falling droplet dies this far above a liquid or solid block. */
    private static final double LANDING_PROBE = 0.04;

    private final float roll;

    public SplashFX(ParticleEnvironment env, double x, double y, double z) {
        this(env, x, y, z, NO_DRIFT, NO_DRIFT);
    }

    public SplashFX(ParticleEnvironment env, double x, double y, double z, float driftX, float driftZ) {
        this(env, x, y, z, driftX, driftZ, NORMAL, NORMAL);
    }

    /** Stronger, scaled variant used when an entity or an item enters water. */
    public SplashFX(ParticleEnvironment env, double x, double y, double z,
            float driftX, float driftZ, float impulse, float sizeMultiplier) {
        super(env, x, y, z, (SIZE_BASE + env.random().nextFloat() * SIZE_SPREAD)
                * Math.max(MIN_SIZE_MULTIPLIER, sizeMultiplier));
        Random random = env.random();
        impulse = Math.max(MIN_IMPULSE, Math.min(MAX_IMPULSE, impulse));
        this.maxAge = AGE_BASE + random.nextInt(AGE_SPREAD) + (int) ((impulse - NORMAL) * AGE_PER_IMPULSE);
        this.targetAlpha = ALPHA_BASE + random.nextFloat() * ALPHA_SPREAD;
        this.alpha = START_ALPHA;

        double angle = random.nextDouble() * FULL_TURN;
        double speed = (SPEED_BASE + random.nextDouble() * SPEED_SPREAD) * impulse;
        this.motionX = Math.cos(angle) * speed + driftX * DRIFT_SHARE;
        this.motionZ = Math.sin(angle) * speed + driftZ * DRIFT_SHARE;
        this.motionY = (LIFT_BASE + random.nextDouble() * LIFT_SPREAD) * impulse;

        this.roll = random.nextInt(ROLL_STEPS) * ROLL_STEP;
        this.sprite = env.sprites().drops().get(random.nextInt(env.sprites().drops().size()));

        env.waterTint().apply(this, x, z);
        setColor(RED_FLOOR + red * RED_GAIN, GREEN_FLOOR + green * GREEN_GAIN, BLUE_FLOOR + blue * BLUE_GAIN);
    }

    @Override
    protected void checkRange() {
        // Short-lived: no range check.
    }

    @Override
    public void update() {
        super.update();
        if (isDead()) return;
        motionY -= GRAVITY;
        motionX *= HORIZONTAL_DRAG;
        motionY *= VERTICAL_DRAG;
        motionZ *= HORIZONTAL_DRAG;
        if (motionY < 0.0) {
            Block below = env.block(floor(x), floor(y - LANDING_PROBE), floor(z));
            if (below.getMaterial().isLiquid() || below.isOpaqueCube()) kill();
        }
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        float life = (age + frame.partialTicks()) / (float) maxAge;
        if (!beginQuad(quads, Math.max(0.0f, 1.0f - life * life))) return;
        // A square billboard keeps the 4x4 drop sprite pixel-like instead of a line.
        quads.billboard(relX(frame), relY(frame), relZ(frame), scale, scale, roll, sprite);
    }
}
