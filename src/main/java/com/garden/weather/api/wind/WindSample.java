package com.garden.weather.api.wind;

/**
 * Wind at one point: a horizontal direction and a speed factor.
 *
 * Speed is relative: 1.0 is the nominal wind, natural gusts stay around it,
 * 0 is calm. Weather particles multiply their configured wind strength by
 * it; other mods pick their own scale (e.g. windmill power = base x speed).
 *
 * Mutable so hot paths can reuse one instance; not thread-safe.
 */
public final class WindSample {

    private float angle;
    private float speed;

    /** Filled by the wind model. */
    public void set(float angleRadians, float speed) {
        this.angle = angleRadians;
        this.speed = speed;
    }

    /** Direction the wind blows towards, rad: 0 = +X (east), PI/2 = +Z (south). */
    public float angle() {
        return angle;
    }

    /** Same direction in degrees, [0, 360). */
    public float degrees() {
        float degrees = (float) Math.toDegrees(angle) % FULL_CIRCLE;
        return degrees < 0.0f ? degrees + FULL_CIRCLE : degrees;
    }

    public float speed() {
        return speed;
    }

    /** X component of direction x speed. */
    public float x() {
        return (float) Math.cos(angle) * speed;
    }

    /** Z component of direction x speed. */
    public float z() {
        return (float) Math.sin(angle) * speed;
    }

    private static final float FULL_CIRCLE = 360.0f;

    @Override
    public String toString() {
        return "WindSample{deg=" + degrees() + ", speed=" + speed + '}';
    }
}
