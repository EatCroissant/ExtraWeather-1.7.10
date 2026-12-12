package com.garden.weather.client.weather.spawn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SpawnRandomTest {

    private static final double EPSILON = 1e-9;
    private static final int SAMPLES = 10000;
    private static final double EXPECTED = 2.25;
    /** Generous bound: the mean of 10k rolls is within 0.05 with overwhelming probability. */
    private static final double MEAN_TOLERANCE = 0.05;
    private static final double WIDTH = 4.0;

    @Test
    public void shareConvertsPercent() {
        assertEquals(0.5, SpawnRandom.share(50), EPSILON);
        assertEquals(0.0, SpawnRandom.share(0), EPSILON);
    }

    @Test
    public void percentBoundsAreDeterministic() {
        SpawnRandom random = new SpawnRandom();
        for (int i = 0; i < SAMPLES; i++) {
            assertFalse(random.percent(0));
            assertTrue(random.percent(100));
        }
    }

    @Test
    public void rollsKeepTheExpectedValue() {
        SpawnRandom random = new SpawnRandom();
        long total = 0;
        for (int i = 0; i < SAMPLES; i++) {
            int rolls = random.rolls(EXPECTED);
            assertTrue(rolls == (int) EXPECTED || rolls == (int) EXPECTED + 1);
            total += rolls;
        }
        assertEquals(EXPECTED, (double) total / SAMPLES, MEAN_TOLERANCE);
    }

    @Test
    public void nonPositiveExpectationRollsNothing() {
        SpawnRandom random = new SpawnRandom();
        assertEquals(0, random.rolls(0.0));
        assertEquals(0, random.rolls(-1.0));
    }

    @Test
    public void centeredStaysInsideTheWidth() {
        SpawnRandom random = new SpawnRandom();
        for (int i = 0; i < SAMPLES; i++) {
            double value = random.centered(WIDTH);
            assertTrue(value >= -WIDTH / 2 && value < WIDTH / 2);
        }
    }
}
