package com.garden.weather.client.events;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LiquidSurfaceTest {

    private static final double EPSILON = 1e-9;
    private static final int Y = 62;

    @Test
    public void sourceBlockIsEightNinthsHigh() {
        assertEquals(Y + 8.0 / 9.0, LiquidSurface.surfaceY(Y, 0), EPSILON);
    }

    @Test
    public void levelsStepDownByOneNinth() {
        for (int meta = 1; meta < LiquidSurface.FALLING_META; meta++) {
            assertEquals(1.0 / 9.0,
                    LiquidSurface.surfaceY(Y, meta - 1) - LiquidSurface.surfaceY(Y, meta), EPSILON);
        }
    }

    @Test
    public void fallingLiquidCountsAsSource() {
        assertEquals(LiquidSurface.surfaceY(Y, 0),
                LiquidSurface.surfaceY(Y, LiquidSurface.FALLING_META), EPSILON);
    }
}
