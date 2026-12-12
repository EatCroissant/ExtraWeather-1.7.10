package com.garden.weather.client.wind;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WindVectorTest {

    private static final float EPSILON = 1e-6f;

    @Test
    public void lengthAndScale() {
        WindVector vector = new WindVector();
        vector.set(3.0f, 4.0f);
        assertEquals(5.0f, vector.length(), EPSILON);
        vector.scale(0.5f);
        assertEquals(1.5f, vector.x(), EPSILON);
        assertEquals(2.0f, vector.z(), EPSILON);
    }
}
