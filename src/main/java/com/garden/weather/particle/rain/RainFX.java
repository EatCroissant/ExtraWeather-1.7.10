package com.garden.weather.particle.rain;

import com.garden.weather.client.weather.WindDrivenRain;
import com.garden.weather.client.wind.WindField;
import com.garden.weather.client.wind.WindVector;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.atmospheric.StreakFX;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.water.RippleFX;
import com.garden.weather.particle.water.SplashFX;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.block.material.Material;

import java.util.Random;

/**
 * Raindrop: a motion-blurred streak falling with the local wind.
 * Hits the snapshot surface (array read); the block world is read only when
 * the drop crosses into a column that rises above it, to find walls.
 */
@SideOnly(Side.CLIENT)
public class RainFX extends Particle {

    private static final int MAX_AGE = 400;
    /** A drop lives 5..15 ticks: a 20-tick fade-in kept it at a third of its opacity. */
    private static final int FADE_IN_TICKS = 3;
    private static final float PERCENT = 100.0f;

    // Drop size variety: big drops are brighter, faster and longer.
    private static final float ALPHA_BASE = 0.6f;
    private static final float ALPHA_DROP_GAIN = 0.4f;
    private static final float SPEED_BASE = 0.85f;
    private static final float SPEED_DROP_GAIN = 0.3f;
    /** Motion-blur length: the distance covered in about 0.6 tick. */
    private static final float STREAK_SHARE = 0.5f;
    private static final float STREAK_BASE = 0.5f;
    private static final float STREAK_SPREAD = 0.25f;
    private static final float WIDTH_BASE = 0.018f;
    private static final float WIDTH_DROP_GAIN = 0.008f;

    /** Full-width line frames; "streak" kept a 1px line in a 16px tile and flickered. */

    // Rendering.
    /** Minimum half-width per block of camera distance (~1.5 px at 1080p, FOV 70). */
    private static final float PIXEL_HALF_WIDTH = 0.0009f;
    /** Thin far drops trade width for alpha, but keep at least this share. */
    private static final float MIN_THIN_ALPHA = 0.3f;
    /** Drops passing through the camera would flash as huge quads. */
    private static final float NEAR_CAMERA_START = 0.6f;
    private static final float NEAR_CAMERA_RANGE = 1.2f;

    // Impact.
    private static final double MIN_SPLASH_RADIUS = 8.0;
    private static final double SPLASH_RADIUS_SHARE = 1.10;
    private static final double LIQUID_IMPACT_LIFT = 0.012;
    private static final double SOLID_IMPACT_LIFT = 0.01;
    /** splashDensity is 0..10: 5 = one ripple and a crown for every second drop. */
    private static final int MAX_SPLASH_DENSITY = 10;
    private static final float RIPPLES_AT_FULL_DENSITY = 2.0f;
    private static final double RIPPLE_SPREAD = 0.55;
    private static final double RIPPLE_LIFT = 0.005;
    private static final int CROWN_DROPS_ON_LIQUID = 3;
    private static final int CROWN_DROPS_ON_SOLID = 4;
    /** The crown loses this many drops at the far edge of the splash radius. */
    private static final float CROWN_FAR_LOSS = 2.0f;
    private static final int MIN_CROWN_DROPS = 1;
    private static final double CROWN_SPREAD = 0.38;
    private static final double CROWN_HEIGHT_SPREAD = 0.05;
    private static final double BLOCK_CENTER = 0.5;

    private final float windX;
    private final float windZ;
    private final float streakHalfLength;
    private final float halfWidth;

    public RainFX(ParticleEnvironment env, double x, double y, double z) {
        super(env, x, y, z, (float) env.settings().rain().size());
        Random random = env.random();
        this.maxAge = MAX_AGE;
        this.fadeInTicks = FADE_IN_TICKS;
        float drop = random.nextFloat();
        this.targetAlpha = settings.rain().opacity() / PERCENT * (ALPHA_BASE + ALPHA_DROP_GAIN * drop);
        float speed = (float) settings.rain().gravity() * (SPEED_BASE + SPEED_DROP_GAIN * drop);
        this.streakHalfLength = speed * scale * STREAK_SHARE * (STREAK_BASE + STREAK_SPREAD * random.nextFloat());
        this.halfWidth = scale * (WIDTH_BASE + WIDTH_DROP_GAIN * drop);

        this.sprite = settings.rain().grainTransparency()
                ? env.sprites().grainyRain().get(random.nextInt(env.sprites().grainyRain().size()))
                : env.sprites().rainLine().first();
        if (this.sprite == null) this.sprite = env.sprites().streak().first();

        // Strength as in the 1.20 original (gravity x windStrength), direction
        // from the local wind field: coherent across the area around the player.
        boolean storm = env.world().isThundering();
        WindVector wind = env.wind().sample(x, z, WindDrivenRain.windStrength(settings, storm));
        float heightFactor = settings.yLevelWindAdjustment() ? WindField.heightFactor(y) : 1.0f;
        this.windX = wind.x() * heightFactor;
        this.windZ = wind.z() * heightFactor;
        this.motionX = windX;
        this.motionZ = windZ;
        this.motionY = -speed;
        env.waterTint().apply(this, x, z);
    }

    @Override
    public ParticleKind kind() {
        return ParticleKind.RAIN;
    }

    @Override
    protected boolean fadesOnBiomeChange() {
        return false;
    }

    @Override
    protected boolean despawnsOutsideEmitter() {
        return true;
    }

    @Override
    public void update() {
        super.update();
        if (isDead()) return;

        WorldView view = env.view();
        int column = floor(x), row = floor(z);
        int nextX = floor(x + motionX), nextZ = floor(z + motionZ);
        int surface = view.surface(nextX, nextZ);
        if (surface == WorldView.UNKNOWN_SURFACE) return;

        if (y >= surface) {
            // Open sky: the only possible hit is the column top (array read).
            if (y + motionY < surface) {
                if (view.precipitation(nextX, nextZ) != PrecipitationType.SNOW) {
                    impact(surface, view.isLiquidSurface(nextX, nextZ));
                }
                kill();
            }
            return;
        }
        // Below the column top: a wall ahead or an overhang above. The
        // snapshot knows only the top, so the real blocks decide.
        if ((nextX != column || nextZ != row) && hitWall(nextX, floor(y), nextZ, column, row)) return;
        int nextY = floor(y + motionY);
        Block below = env.block(nextX, nextY, nextZ);
        boolean liquid = below.getMaterial().isLiquid();
        if (liquid || below.isOpaqueCube()) {
            impact(nextY + 1, liquid);
            kill();
        }
    }

    /** A drop hitting glass stops here. The glass weather layer handles runoff. */
    private boolean hitWall(int wallX, int wallY, int wallZ, int column, int row) {
        Block wall = env.block(wallX, wallY, wallZ);
        if (!wall.isOpaqueCube() && !isGlassOrLeaves(wall)) return false;
        if (settings.doStreakParticles() && isLeaves(wall)) {
            if (settings.doSplashParticles()) {
                env.sink().add(new SplashFX(env, x, y, z));
            }
            env.sink().add(new StreakFX(env, wallX + BLOCK_CENTER, y, wallZ + BLOCK_CENTER,
                    wallX - column, wallZ - row));
        }
        kill();
        return true;
    }

    private static boolean isGlassOrLeaves(Block block) {
        return block instanceof BlockGlass || isLeaves(block);
    }

    private static boolean isLeaves(Block block) {
        return block instanceof BlockLeavesBase || block.getMaterial() == Material.leaves;
    }

    private void impact(int surface, boolean liquid) {
        double dx = x - camera.x();
        double dz = z - camera.z();
        double visibleRadius = Math.max(MIN_SPLASH_RADIUS, settings.particleRadius() * SPLASH_RADIUS_SHARE);
        double distanceSq = dx * dx + dz * dz;
        if (distanceSq > visibleRadius * visibleRadius) return;

        Random random = env.random();
        double impactY = surface + (liquid ? LIQUID_IMPACT_LIFT : SOLID_IMPACT_LIFT);
        float splashChance = Math.max(0, Math.min(MAX_SPLASH_DENSITY, settings.rain().splashDensity()))
                / (float) MAX_SPLASH_DENSITY;

        if (liquid && settings.doRippleParticles()) {
            float expected = splashChance * RIPPLES_AT_FULL_DENSITY;
            int ripples = (int) expected + (random.nextFloat() < expected - (int) expected ? 1 : 0);
            for (int i = 0; i < ripples; i++) {
                env.sink().add(new RippleFX(env,
                        x + centered(random, RIPPLE_SPREAD), impactY + RIPPLE_LIFT, z + centered(random, RIPPLE_SPREAD)));
            }
        }

        if (!settings.doSplashParticles() || random.nextFloat() >= splashChance) return;
        // A small crown of droplets, drawn by this mod: vanilla addRainParticles
        // is disabled by the coremod.
        float far = (float) Math.min(1.0, Math.sqrt(distanceSq) / visibleRadius);
        int base = liquid ? CROWN_DROPS_ON_LIQUID : CROWN_DROPS_ON_SOLID;
        int count = Math.max(MIN_CROWN_DROPS, Math.round(base - far * CROWN_FAR_LOSS));
        for (int i = 0; i < count; i++) {
            env.sink().add(new SplashFX(env,
                    x + centered(random, CROWN_SPREAD),
                    impactY + random.nextDouble() * CROWN_HEIGHT_SPREAD,
                    z + centered(random, CROWN_SPREAD),
                    windX, windZ));
        }
    }

    private static double centered(Random random, double width) {
        return (random.nextDouble() - 0.5) * width;
    }

    @Override
    protected boolean samplesLightAtRender() {
        return true;
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        // Thin-line anti-aliasing: never narrower than ~1.5 screen pixels;
        // the extra width is paid for with alpha, so distant rain reads as
        // a soft haze instead of flickering sub-pixel lines.
        float distance = cameraDistance(frame);
        float minHalfWidth = distance * PIXEL_HALF_WIDTH;
        float width = halfWidth;
        float fade = edgeFade(frame);
        if (width < minHalfWidth) {
            fade *= Math.max(MIN_THIN_ALPHA, width / minHalfWidth);
            width = minHalfWidth;
        }
        fade *= clamp01((distance - NEAR_CAMERA_START) / NEAR_CAMERA_RANGE);
        float opacity = alpha * fade;
        if (sprite == null || opacity <= MIN_VISIBLE_ALPHA) return;
        // A fast drop can cross several light cells per tick. Sample the displayed centre.
        float t = frame.partialTicks();
        double px = prevX + (x - prevX) * t;
        double py = prevY + (y - prevY) * t;
        double pz = prevZ + (z - prevZ) * t;
        int packed = lightAt(px, py, pz, 1);
        // Let warm light through the blue water tint. The lightmap supplies the actual hue.
        float block = (packed & 0xFFFF) / 240f;
        float reflection = 0.65f * block * block;
        quads.lightmap(packed);
        quads.color(red + (1f - red) * reflection, green + (1f - green) * reflection,
                blue + (1f - blue) * reflection, opacity);
        // Aligned with the velocity that advances the drop.
        quads.streak(px - frame.cameraX(), py - frame.cameraY(), pz - frame.cameraZ(),
                (float) motionX, (float) motionY, (float) motionZ, width, streakHalfLength, sprite);
    }
}
