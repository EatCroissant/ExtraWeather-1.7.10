package com.garden.weather.client.weather.spawn;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.Random;

/** Random helpers shared by the emitters of one sampler. */
@SideOnly(Side.CLIENT)
final class SpawnRandom {

    /** Config densities are percentages. */
    private static final double PERCENT = 100.0;
    private static final double CENTERED = 0.5;

    private final Random random = new Random();

    /** Config percentage as a share: 50 -> 0.5. */
    static double share(double percent) {
        return percent / PERCENT;
    }

    double nextDouble() {
        return random.nextDouble();
    }

    float nextFloat() {
        return random.nextFloat();
    }

    /** True with probability {@code percent} / 100. */
    boolean percent(double percent) {
        return random.nextFloat() < share(percent);
    }

    /** Expected value to an integer count: floor plus a random remainder. */
    int rolls(double expected) {
        if (expected <= 0.0) return 0;
        int whole = (int) expected;
        return random.nextDouble() < expected - whole ? whole + 1 : whole;
    }

    /** Uniform value in {@code [-width/2, width/2)}. */
    double centered(double width) {
        return (random.nextDouble() - CENTERED) * width;
    }
}
