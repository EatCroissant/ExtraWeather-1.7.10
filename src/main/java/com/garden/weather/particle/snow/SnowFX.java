package com.garden.weather.particle.snow;

import com.garden.weather.client.wind.WindField;
import com.garden.weather.client.wind.WindVector;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.Random;

/**
 * Snowflake: falls slowly, sways and spins, melts into the surface.
 * Reads only the snapshot surface: a flake above the precipitation height
 * cannot be inside an opaque block, so block checks were redundant.
 */
@SideOnly(Side.CLIENT)
public class SnowFX extends Particle {

    /** Mean fall speed = Snow.gravity x this (0.08 gives the old constant 0.06). */
    private static final double FALL_SPEED_SHARE = 0.75;
    private static final double MIN_FALL_SPEED = 0.01;
    private static final float PERCENT = 100.0f;
    private static final float FULL_TURN = (float) (Math.PI * 2.0);

    // Flake variety: small flakes fall slower and flutter more.
    private static final float SIZE_BASE = 0.65f;
    private static final float SIZE_FLAKE_GAIN = 0.55f;
    private static final double FALL_BASE = 0.75;
    private static final double FALL_FLAKE_GAIN = 0.5;
    private static final float SWAY_FREQUENCY_MIN = 0.06f;
    private static final float SWAY_FREQUENCY_SPREAD = 0.08f;
    private static final float SWAY_AMPLITUDE_BASE = 0.012f;
    private static final float SWAY_AMPLITUDE_SMALL_GAIN = 0.018f;
    /** Z sway runs at this share of the X frequency: an ellipse, not a circle. */
    private static final float SWAY_Z_RATIO = 0.7f;
    private static final float ALPHA_BASE = 0.75f;
    private static final float ALPHA_FLAKE_GAIN = 0.25f;
    /** Extra lifetime beyond the time needed to fall through the radius. */
    private static final int LIFETIME_MARGIN = 20;

    /** Within this height above the surface the wind is stronger: flakes swirl while settling. */
    private static final double NEAR_GROUND_BLOCKS = 7.0;
    private static final float NEAR_GROUND_WIND = 1.3f;

    private final float spin;
    private final double fallSpeed;
    private final float swayPhase;
    private final float swayFrequency;
    private final float swayAmplitude;
    private float roll;

    /** Mean fall speed of a flake; emitters use it for wind compensation. */
    public static double fallSpeed(WeatherSettings settings) {
        return Math.max(MIN_FALL_SPEED, settings.snow().gravity() * FALL_SPEED_SHARE);
    }

    /** Refilled every tick: sampling the wind must not allocate per flake. */
    private final WindVector windSample = new WindVector();

    public SnowFX(ParticleEnvironment env, double x, double y, double z) {
        super(env, x, y, z, (float) env.settings().snow().size());
        Random random = env.random();
        float flake = random.nextFloat();
        this.scale *= SIZE_BASE + SIZE_FLAKE_GAIN * flake;
        this.fallSpeed = fallSpeed(settings) * (FALL_BASE + FALL_FLAKE_GAIN * flake);
        this.swayPhase = random.nextFloat() * FULL_TURN;
        this.swayFrequency = SWAY_FREQUENCY_MIN + random.nextFloat() * SWAY_FREQUENCY_SPREAD;
        this.swayAmplitude = SWAY_AMPLITUDE_BASE + (1.0f - flake) * SWAY_AMPLITUDE_SMALL_GAIN;
        // Slow flakes need enough time to reach the ground inside the radius.
        this.maxAge = (int) Math.ceil(settings.particleRadius() / fallSpeed) + LIFETIME_MARGIN;
        this.sprite = env.sprites().snowFlakes().get(random.nextInt(env.sprites().snowFlakes().size()));
        this.targetAlpha = settings.snow().opacity() / PERCENT * (ALPHA_BASE + ALPHA_FLAKE_GAIN * flake);
        this.motionY = -fallSpeed;
        boolean storm = env.world().isThundering();
        this.spin = (float) (settings.snow().rotationAmount()
                * (storm ? settings.snow().stormRotationAmount() : 1.0)
                * (random.nextBoolean() ? 1 : -1));
        this.roll = random.nextFloat() * FULL_TURN;
    }

    @Override
    public ParticleKind kind() {
        return ParticleKind.SNOW;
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
        // Move first: the centre must cross the surface before the flake dies.
        motionY = -fallSpeed;
        super.update();
        if (isDead()) return;
        roll += spin;

        int surface = env.view().surface(floor(x), floor(z));
        boolean known = surface != WorldView.UNKNOWN_SURFACE;
        if (known && y <= surface) {
            y = prevY = surface;
            kill();
            return;
        }

        float strength = (float) (settings.snow().gravity() * (env.world().isThundering()
                ? settings.snow().stormWindStrength() : settings.snow().windStrength()));
        if (settings.yLevelWindAdjustment()) strength *= WindField.heightFactor(y);
        if (known && y - surface <= NEAR_GROUND_BLOCKS) strength *= NEAR_GROUND_WIND;
        WindVector wind = env.wind().sample(x, z, strength, windSample);
        // Flutter: a slow elliptic sway on top of the wind.
        float phase = swayPhase + age * swayFrequency;
        motionX = wind.x() + Math.cos(phase) * swayAmplitude;
        motionZ = wind.z() + Math.sin(phase * SWAY_Z_RATIO) * swayAmplitude;
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        // A 2 x size quad: small flakes, so a billboard seen edge-on never shows.
        if (!beginQuad(quads, edgeFade(frame))) return;
        quads.billboard(relX(frame), relY(frame), relZ(frame), scale, scale, roll, sprite);
    }
}
