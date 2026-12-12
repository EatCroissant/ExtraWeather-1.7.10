package com.garden.weather.particle.atmospheric;

import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockLeavesBase;

import java.util.Random;

/**
 * Water running down the face of a block hit by rain. Lives against a wall,
 * so it reads the real blocks: the snapshot knows only column tops.
 */
@SideOnly(Side.CLIENT)
public class StreakFX extends Particle {

    private static final float SCALE = 0.5f;
    private static final int MAX_AGE = 60;
    /** Flickering gravity as in the original: a new random speed every interval. */
    private static final int DRIP_INTERVAL = 10;
    private static final double MAX_DRIP_SPEED = 0.1;
    /** Quad of 0.4 x 1.2 blocks: the portrait proportion of the texture. */
    private static final float HALF_WIDTH = 0.2f;
    private static final float HALF_HEIGHT = 0.6f;
    private static final double CENTER_LIFT = 0.25;
    /** Pulled this far off the face so it does not z-fight with the block. */
    private static final double FACE_OFFSET = 0.06;
    private static final String DRIP_PARTICLE = "dripWater";

    private final int faceX;
    private final int faceZ;

    public StreakFX(ParticleEnvironment env, double x, double y, double z, int faceX, int faceZ) {
        super(env, x, y, z, SCALE);
        this.faceX = Integer.signum(faceX);
        this.faceZ = Integer.signum(faceZ);
        this.maxAge = MAX_AGE;
        this.sprite = env.sprites().streak().first();
        env.waterTint().apply(this, x, z);
    }

    @Override
    public void update() {
        if (!beginTick()) {
            dripAndDie();
            return;
        }
        if (!updateFade()) return;
        Random random = env.random();
        if (age % DRIP_INTERVAL == 0 && random.nextBoolean()) {
            motionY = -random.nextDouble() * MAX_DRIP_SPEED;
        }
        y += motionY;

        Block facing = env.block(floor(x) + faceX, floor(y), floor(z) + faceZ);
        Block inside = env.block(floor(x), floor(y), floor(z));
        boolean onWall = facing.isOpaqueCube() || facing instanceof BlockGlass || facing instanceof BlockLeavesBase;
        if (!onWall || inside.isOpaqueCube()) {
            dripAndDie();
            return;
        }
        sampleLight();
    }

    private void dripAndDie() {
        env.vanillaEffects().spawn(DRIP_PARTICLE, x, y, z);
        kill();
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        if (!beginQuad(quads, 1.0f)) return;
        quads.diagonal(relX(frame) - faceX * FACE_OFFSET, relY(frame) + CENTER_LIFT,
                relZ(frame) - faceZ * FACE_OFFSET, HALF_WIDTH, HALF_HEIGHT, sprite);
    }
}
