package com.garden.weather.particle;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.garden.weather.config.TestSettings;
import com.garden.weather.config.WeatherSettings;

import org.junit.Test;

public class ParticleReachTest {

    private static final double EPSILON = 1e-9;
    private static final int SMALL_RADIUS = 8;
    private static final int LARGE_RADIUS = 100;

    @Test
    public void smallRadiusUsesTheMinimums() {
        ParticleReach reach = new ParticleReach(TestSettings.withRadius(SMALL_RADIUS));
        assertEquals(SMALL_RADIUS, reach.emitter(), EPSILON);
        assertEquals(96.0, reach.sandTransport(), EPSILON);
        assertEquals(160.0, reach.distantHaze(), EPSILON);
        assertEquals(64.0, reach.veil(), EPSILON);
    }

    @Test
    public void largeRadiusScales() {
        ParticleReach reach = new ParticleReach(TestSettings.withRadius(LARGE_RADIUS));
        assertEquals(LARGE_RADIUS * 4.0, reach.sandTransport(), EPSILON);
        assertEquals(LARGE_RADIUS * 8.0, reach.distantHaze(), EPSILON);
        assertEquals(LARGE_RADIUS * 2.5, reach.veil(), EPSILON);
    }

    @Test
    public void reachFollowsSettingChanges() {
        WeatherSettings settings = TestSettings.withRadius(SMALL_RADIUS);
        ParticleReach reach = new ParticleReach(settings);
        TestSettings.setRadius(settings, LARGE_RADIUS);
        assertEquals(LARGE_RADIUS, reach.emitter(), EPSILON);
        assertTrue(reach.worldReadBlocks() >= reach.sandTransport());
    }
}
