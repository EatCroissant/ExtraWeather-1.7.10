package com.garden.weather.client.wind;

import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.wind.WindModel;
import com.garden.weather.wind.WindState;
import com.garden.weather.wind.WindStateSource;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.world.World;

/**
 * The wind every weather particle drifts with. The natural wind is the
 * server's ({@link WindModel} over the synced {@link WindState}), so all
 * players see the same wind and other mods read it through the API; the
 * debug experiments (direct, vortex, pressure) are local to this client.
 *
 * Threads: {@link #tick} and the experiment setters run on the main thread
 * while the particle worker is idle; {@link #sample} only reads.
 */
@SideOnly(Side.CLIENT)
public final class WindField {

    /** Wind weakens towards the ground: full strength from this height up... */
    private static final double FULL_WIND_HEIGHT_START = 64.0;
    /** ...growing linearly over this many blocks above the start. */
    private static final double FULL_WIND_HEIGHT_RANGE = 40.0;
    private static final float MIN_HEIGHT_FACTOR = 0.01f;
    private static final float MAX_HEIGHT_FACTOR = 1.0f;

    /** Experiments: a negative strength means "use the caller's strength". */
    private static final float CALLER_STRENGTH = -1.0f;
    /** Spatial frequency of the pressure bands, radians per block. */
    private static final double PRESSURE_WAVE_FREQUENCY = 0.06;
    /** Below this distance from the camera the vortex is still. */
    private static final double VORTEX_CORE = 0.001;
    private static final float DEFAULT_SPAWN_COMPENSATION = 1.0f;
    private static final float MAX_SPAWN_COMPENSATION = 4.0f;
    /** Until the first tick: some natural wind rather than none. */
    private static final long INITIAL_SEED = 0L;

    private final ClientCamera camera;
    private final WindStateSource source;
    private WindMode mode = WindMode.NATURAL;
    private float experimentAngle;
    private float experimentStrength = CALLER_STRENGTH;
    private float spawnCompensation = DEFAULT_SPAWN_COMPENSATION;

    // Per tick: the parts of the natural wind that do not depend on position.
    private WindState state = WindState.natural(INITIAL_SEED);
    private long time;
    private float baseAngle;
    private float gust;

    public WindField(ClientCamera camera, WindStateSource source) {
        this.camera = camera;
        this.source = source;
    }

    public void tick(World world) {
        tick(source.state(world), world.getTotalWorldTime());
    }

    /** One tick from an explicit state and world time; {@link #tick(World)} reads both from the world. */
    void tick(WindState current, long worldTime) {
        state = current;
        time = worldTime;
        baseAngle = WindModel.baseAngle(state.seed(), time);
        gust = WindModel.gust(state.seed(), time);
    }

    /** Wind strength factor at height {@code y}: clamp((y - 64) / 40, 0.01, 1). */
    public static float heightFactor(double y) {
        float t = (float) ((y - FULL_WIND_HEIGHT_START) / FULL_WIND_HEIGHT_RANGE);
        return Math.max(MIN_HEIGHT_FACTOR, Math.min(MAX_HEIGHT_FACTOR, t));
    }

    /** Wind at a world point into {@code out}; strength = gravity x windStrength. */
    public WindVector sample(double x, double z, float strength, WindVector out) {
        float s = experimentStrength >= 0.0f ? experimentStrength : strength;
        switch (mode) {
            case DIRECT:
                out.set((float) Math.cos(experimentAngle) * s, (float) Math.sin(experimentAngle) * s);
                break;
            case VORTEX:
                double dx = x - camera.x();
                double dz = z - camera.z();
                double len = Math.sqrt(dx * dx + dz * dz);
                if (len < VORTEX_CORE) out.set(0.0f, 0.0f);
                else out.set((float) (-dz / len * s), (float) (dx / len * s));
                break;
            case PRESSURE:
                float wave = (float) Math.sin((x * Math.cos(experimentAngle) + z * Math.sin(experimentAngle))
                        * PRESSURE_WAVE_FREQUENCY);
                out.set((float) Math.cos(experimentAngle) * wave * s, (float) Math.sin(experimentAngle) * wave * s);
                break;
            default:
                sampleNatural(x, z, strength, out);
                break;
        }
        return out;
    }

    /** Same as {@link WindModel#sample} with the position-free parts cached for the tick. */
    private void sampleNatural(double x, double z, float strength, WindVector out) {
        float angle;
        float speed;
        if (state.isOverridden()) {
            angle = state.angle();
            speed = state.speed();
        } else {
            angle = baseAngle + WindModel.cellTurn(state.seed(), WindModel.cell(x), WindModel.cell(z), time);
            speed = gust;
        }
        float magnitude = strength * speed;
        out.set((float) Math.cos(angle) * magnitude, (float) Math.sin(angle) * magnitude);
    }

    /** Convenience for one-off samples (spawn, GUI); hot paths reuse a vector. */
    public WindVector sample(double x, double z, float strength) {
        return sample(x, z, strength, new WindVector());
    }

    public void setNatural() {
        mode = WindMode.NATURAL;
        experimentStrength = CALLER_STRENGTH;
    }

    public void setDirect(float degrees, float strength) {
        setExperiment(WindMode.DIRECT, degrees, strength);
    }

    public void setVortex(float strength) {
        setExperiment(WindMode.VORTEX, (float) Math.toDegrees(experimentAngle), strength);
    }

    public void setPressure(float degrees, float strength) {
        setExperiment(WindMode.PRESSURE, degrees, strength);
    }

    public String experimentDescription() {
        return "mode=" + mode.label() + " angleDeg=" + Math.toDegrees(experimentAngle)
                + " strength=" + experimentStrength + " lead=" + spawnCompensation
                + " server=" + state;
    }

    public void setSpawnCompensation(float value) {
        spawnCompensation = Math.max(0.0f, Math.min(MAX_SPAWN_COMPENSATION, value));
    }

    /** How far emitters shift spawns up-wind, in fall times; 0 disables the lead. */
    public float spawnCompensation() {
        return spawnCompensation;
    }

    private void setExperiment(WindMode mode, float degrees, float strength) {
        this.mode = mode;
        this.experimentAngle = (float) Math.toRadians(degrees);
        this.experimentStrength = Math.max(0.0f, strength);
    }
}
