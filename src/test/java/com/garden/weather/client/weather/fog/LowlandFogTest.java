package com.garden.weather.client.weather.fog;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class LowlandFogTest {
    @Test
    public void flatWaterAndShallowValleysCollectMist() {
        assertEquals(1f, LowlandFog.weight(0, true), 0f);
        assertEquals(0f, LowlandFog.weight(1, false), 0f);
        assertEquals(1f / 3f, LowlandFog.weight(2, false), 0f);
        assertEquals(1f, LowlandFog.weight(12, false), 0f);
    }

    @Test
    public void usesLowerOfOpposingBanks() {
        assertEquals(6, LowlandFog.relief(64, 70, 77, 62, 63));
        assertEquals(5, LowlandFog.relief(64, -1, 80, 69, 72));
    }

    @Test
    public void rejectsSlopeAndIncompletePairs() {
        assertEquals(0, LowlandFog.relief(64, 55, 75, 58, 71));
        assertEquals(0, LowlandFog.relief(64, -1, 75, -1, 80));
        assertEquals(0, LowlandFog.relief(64, 64, 64, 64, 64));
    }
}
