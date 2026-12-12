package com.garden.weather.api.wind;

import com.garden.weather.wind.WindControl;
import com.garden.weather.wind.WindModel;
import com.garden.weather.wind.WindState;
import com.garden.weather.wind.WindStateSource;

import net.minecraft.world.World;

/**
 * Public wind API of ExtraWeather.
 *
 * The server owns the wind of every dimension and syncs it to clients, so a
 * query gives the same answer on the server and on every client at the same
 * world tick. Reads work on both sides: on a server world they read the
 * authoritative state, on a client world the synced copy.
 *
 * Changes (override / clear) are server-side only, saved with the world and
 * sent to the dimension's players. Call from the server thread.
 *
 * <pre>
 * WindSample wind = WindApi.sample(world, x, z);
 * double power = basePower * wind.speed();
 * WindApi.setOverride(world, 90.0f, 2.0f); // strong wind towards +Z
 * </pre>
 */
public final class WindApi {

    /** Used before the mod is initialised or for a world without a source. */
    private static final WindState FALLBACK = WindState.natural(0L);

    private static volatile WindControl server;
    private static volatile WindStateSource client;

    private WindApi() {
    }

    /** Wind at a point of {@code world} at its current tick, into {@code out}. */
    public static WindSample sample(World world, double x, double z, WindSample out) {
        return WindModel.sample(state(world), world.getTotalWorldTime(), x, z, out);
    }

    /** Wind at a point of {@code world} at its current tick. */
    public static WindSample sample(World world, double x, double z) {
        return sample(world, x, z, new WindSample());
    }

    /** Whether the dimension's wind is fixed by {@link #setOverride} instead of natural. */
    public static boolean isOverridden(World world) {
        return state(world).isOverridden();
    }

    /**
     * Fixes the wind of the whole dimension.
     *
     * @param degrees direction the wind blows towards: 0 = +X (east), 90 = +Z (south)
     * @param speed   speed factor, 1 = nominal; must be finite and not negative
     * @throws IllegalStateException    on a client world
     * @throws IllegalArgumentException on a bad speed or angle
     */
    public static void setOverride(World world, float degrees, float speed) {
        if (Float.isNaN(degrees) || Float.isInfinite(degrees)) {
            throw new IllegalArgumentException("wind angle must be finite: " + degrees);
        }
        if (Float.isNaN(speed) || Float.isInfinite(speed) || speed < 0.0f) {
            throw new IllegalArgumentException("wind speed must be finite and >= 0: " + speed);
        }
        control(world).setOverride(world, (float) Math.toRadians(degrees), speed);
    }

    /** Back to the natural wind. @throws IllegalStateException on a client world */
    public static void clearOverride(World world) {
        control(world).clearOverride(world);
    }

    // --- internal wiring, called by ExtraWeather itself ------------------------

    /** Internal: the server-side wind, bound once at init. */
    public static void bindServer(WindControl control) {
        server = control;
    }

    /** Internal: the client-side synced wind, bound once at client init. */
    public static void bindClient(WindStateSource source) {
        client = source;
    }

    private static WindState state(World world) {
        WindStateSource source = world.isRemote ? client : server;
        return source == null ? FALLBACK : source.state(world);
    }

    private static WindControl control(World world) {
        if (world.isRemote) {
            throw new IllegalStateException("the wind is changed on the server only");
        }
        WindControl control = server;
        if (control == null) throw new IllegalStateException("ExtraWeather is not initialised yet");
        return control;
    }
}
