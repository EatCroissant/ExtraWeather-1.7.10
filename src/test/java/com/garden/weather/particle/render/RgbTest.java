package com.garden.weather.particle.render;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RgbTest {

    private static final float EPSILON = 1e-6f;

    @Test
    public void channelsAreUnpacked() {
        int color = 0xFF8000;
        assertEquals(1.0f, Rgb.red(color), EPSILON);
        assertEquals(128 / 255.0f, Rgb.green(color), EPSILON);
        assertEquals(0.0f, Rgb.blue(color), EPSILON);
    }

    @Test
    public void alphaByteIsIgnored() {
        assertEquals(Rgb.red(0x123456), Rgb.red(0xFF123456), EPSILON);
    }
}
