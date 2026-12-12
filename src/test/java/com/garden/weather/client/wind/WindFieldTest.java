package com.garden.weather.client.wind;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.wind.WindState;

import org.junit.Test;

public class WindFieldTest {

    private static final float EPSILON = 1e-4f;
    private static final float STRENGTH = 0.3f;
    private static final float EXPERIMENT_STRENGTH = 0.5f;
    private static final float EAST = 0.0f;
    private static final float SOUTH = 90.0f;
    private static final double FAR = 1000.0;
    private static final float SOUTH_RADIANS = (float) (Math.PI / 2.0);
    private static final float FULL_SPEED = 1.0f;

    @Test
    public void heightFactorIsClampedAndLinear() {
        assertEquals(0.01f, WindField.heightFactor(0.0), EPSILON);
        assertEquals(0.01f, WindField.heightFactor(64.0), EPSILON);
        assertEquals(0.5f, WindField.heightFactor(84.0), EPSILON);
        assertEquals(1.0f, WindField.heightFactor(104.0), EPSILON);
        assertEquals(1.0f, WindField.heightFactor(255.0), EPSILON);
    }

    @Test
    public void naturalWindHasTheCallersStrength() {
        // An overridden state at full speed: the natural branch must return exactly the caller's strength.
        WindField wind = wind();
        wind.tick(WindState.natural(0L).withOverride(SOUTH_RADIANS, FULL_SPEED), 0L);
        WindVector out = new WindVector();
        for (double x = -FAR; x <= FAR; x += FAR / 7) {
            assertEquals(STRENGTH, wind.sample(x, -x, STRENGTH, out).length(), EPSILON);
        }
    }

    @Test
    public void sampleRefillsTheGivenVector() {
        WindField wind = wind();
        WindVector out = new WindVector();
        assertSame(out, wind.sample(0.0, 0.0, STRENGTH, out));
    }

    @Test
    public void directOverridesStrengthAndDirection() {
        WindField wind = wind();
        wind.setDirect(SOUTH, EXPERIMENT_STRENGTH);
        WindVector out = wind.sample(FAR, FAR, STRENGTH);
        assertEquals(0.0f, out.x(), EPSILON);
        assertEquals(EXPERIMENT_STRENGTH, out.z(), EPSILON);

        wind.setNatural();
        wind.tick(WindState.natural(0L).withOverride(SOUTH_RADIANS, FULL_SPEED), 0L);
        assertEquals(STRENGTH, wind.sample(FAR, FAR, STRENGTH).length(), EPSILON);
    }

    @Test
    public void vortexCirclesTheCamera() {
        WindField wind = wind();
        wind.setVortex(EXPERIMENT_STRENGTH);
        // Camera at the origin: east of it the wind blows along +z (tangent).
        WindVector east = wind.sample(FAR, 0.0, STRENGTH);
        assertEquals(0.0f, east.x(), EPSILON);
        assertEquals(EXPERIMENT_STRENGTH, east.z(), EPSILON);
        assertEquals(0.0f, wind.sample(0.0, 0.0, STRENGTH).length(), EPSILON);
    }

    @Test
    public void pressureBandsFollowTheAngle() {
        WindField wind = wind();
        wind.setPressure(EAST, EXPERIMENT_STRENGTH);
        WindVector out = wind.sample(FAR, FAR, STRENGTH);
        assertEquals(0.0f, out.z(), EPSILON);
        assertAtMost(EXPERIMENT_STRENGTH, Math.abs(out.x()));
    }

    @Test
    public void spawnCompensationIsClamped() {
        WindField wind = wind();
        wind.setSpawnCompensation(-1.0f);
        assertEquals(0.0f, wind.spawnCompensation(), EPSILON);
        wind.setSpawnCompensation(100.0f);
        assertEquals(4.0f, wind.spawnCompensation(), EPSILON);
    }

    private static WindField wind() {
        return new WindField(new ClientCamera(), world -> WindState.natural(0L));
    }

    private static void assertAtMost(float bound, float value) {
        if (value > bound + EPSILON) throw new AssertionError(value + " > " + bound);
    }
}
