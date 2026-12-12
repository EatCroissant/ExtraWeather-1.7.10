package com.garden.weather.wind;

import com.garden.weather.api.wind.WindSample;

/**
 * The wind as a pure function of ({@link WindState}, world tick, x, z).
 * Server and clients evaluate the same function with the same synced state
 * and the vanilla-synced world time, so they agree without streaming the
 * field.
 *
 * Natural wind: a base direction that wanders slowly, cells of
 * {@link #CELL_SIZE} blocks turned slightly off it, and gusts that scale the
 * speed. Every random value is a hash of the seed and a time knot,
 * smoothly interpolated between knots.
 */
public final class WindModel {

    /** Side of a wind cell in blocks. */
    public static final int CELL_SIZE = 16;

    /** Ticks between knots of the base direction: it turns over minutes. */
    private static final long BASE_PERIOD = 6000L;
    /** The base direction wanders this far either way of its seed direction, rad. */
    private static final float BASE_SWING = (float) Math.PI;
    /** Ticks between knots of a cell's turn. */
    private static final long CELL_PERIOD = 120L;
    /** Largest turn of a cell off the base direction, rad. */
    private static final float CELL_TURN = 0.35f;
    /** Ticks between gust knots. */
    private static final long GUST_PERIOD = 240L;
    /** Gusts scale the speed within 1 +/- this. */
    private static final float GUST_AMPLITUDE = 0.25f;
    private static final float NOMINAL_SPEED = 1.0f;

    // Independent streams of one seed.
    private static final long SALT_HEADING = 0x48454144L;
    private static final long SALT_BASE = 0x42415345L;
    private static final long SALT_CELL = 0x43454C4CL;
    private static final long SALT_PHASE = 0x50484153L;
    private static final long SALT_GUST = 0x47555354L;

    // Large odd multipliers that spread coordinates over the 64-bit key.
    private static final long PRIME_A = 0x9E3779B97F4A7C15L;
    private static final long PRIME_B = 0xC2B2AE3D27D4EB4FL;
    private static final long PRIME_KNOT = 0x165667B19E3779F9L;

    // SplitMix64 finaliser.
    private static final int MIX_SHIFT_1 = 30;
    private static final int MIX_SHIFT_2 = 27;
    private static final int MIX_SHIFT_3 = 31;
    private static final long MIX_MUL_1 = 0xBF58476D1CE4E5B9L;
    private static final long MIX_MUL_2 = 0x94D049BB133111EBL;

    /** The top 24 bits of a hash become a float in [0, 1). */
    private static final int UNIT_SHIFT = 40;
    private static final float UNIT_SCALE = 1.0f / (1 << 24);
    private static final float SIGNED_SPAN = 2.0f;
    private static final float SIGNED_OFFSET = 1.0f;
    private static final float SMOOTH_A = 3.0f;
    private static final float SMOOTH_B = 2.0f;

    private WindModel() {
    }

    /** Fills {@code out} with the wind at a point and tick. */
    public static WindSample sample(WindState state, long time, double x, double z, WindSample out) {
        if (state.isOverridden()) {
            out.set(state.angle(), state.speed());
        } else {
            long seed = state.seed();
            out.set(baseAngle(seed, time) + cellTurn(seed, cell(x), cell(z), time), gust(seed, time));
        }
        return out;
    }

    /** Natural base direction, rad; the same everywhere. */
    public static float baseAngle(long seed, long time) {
        float heading = signed(mix(seed ^ SALT_HEADING)) * (float) Math.PI;
        return heading + noise(seed ^ SALT_BASE, 0, 0, time, BASE_PERIOD) * BASE_SWING;
    }

    /** Turn of one cell off the base direction, rad. */
    public static float cellTurn(long seed, int cellX, int cellZ, long time) {
        // Each cell is offset in time so the cells do not all turn on the same tick.
        long phase = Math.floorMod(mix(key(seed ^ SALT_PHASE, cellX, cellZ, 0L)), CELL_PERIOD);
        return noise(seed ^ SALT_CELL, cellX, cellZ, time + phase, CELL_PERIOD) * CELL_TURN;
    }

    /** Natural speed factor around 1; the same everywhere. */
    public static float gust(long seed, long time) {
        return NOMINAL_SPEED + noise(seed ^ SALT_GUST, 0, 0, time, GUST_PERIOD) * GUST_AMPLITUDE;
    }

    public static int cell(double coordinate) {
        return (int) Math.floor(coordinate / CELL_SIZE);
    }

    /** Smooth value noise in [-1, 1] over time for one (stream, a, b). */
    private static float noise(long stream, int a, int b, long time, long period) {
        long knot = Math.floorDiv(time, period);
        float t = (float) (time - knot * period) / period;
        float smooth = t * t * (SMOOTH_A - SMOOTH_B * t);
        float from = signed(mix(key(stream, a, b, knot)));
        float to = signed(mix(key(stream, a, b, knot + 1)));
        return from + (to - from) * smooth;
    }

    private static long key(long stream, int a, int b, long knot) {
        return stream + a * PRIME_A + b * PRIME_B + knot * PRIME_KNOT;
    }

    private static long mix(long value) {
        value = (value ^ (value >>> MIX_SHIFT_1)) * MIX_MUL_1;
        value = (value ^ (value >>> MIX_SHIFT_2)) * MIX_MUL_2;
        return value ^ (value >>> MIX_SHIFT_3);
    }

    /** Hash to [-1, 1). */
    private static float signed(long hash) {
        return ((hash >>> UNIT_SHIFT) * UNIT_SCALE) * SIGNED_SPAN - SIGNED_OFFSET;
    }
}
