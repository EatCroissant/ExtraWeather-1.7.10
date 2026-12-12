package com.garden.weather.particle.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

public class SpriteSetTest {

    private static final float EPSILON = 1e-6f;
    private static final int COUNT = 3;

    @Test
    public void numberedResolvesEachFrame() {
        FakeSource source = new FakeSource();
        SpriteSet set = SpriteSet.numbered(source, "snow", COUNT);
        assertEquals(COUNT, set.size());
        for (int i = 0; i < COUNT; i++) {
            assertEquals(source.minU("snow" + i), set.get(i).minU, EPSILON);
        }
    }

    @Test
    public void indexIsClampedToTheSet() {
        FakeSource source = new FakeSource();
        SpriteSet set = SpriteSet.numbered(source, "drop", COUNT);
        assertEquals(set.get(0).minU, set.get(-5).minU, EPSILON);
        assertEquals(set.get(COUNT - 1).minU, set.get(COUNT + 10).minU, EPSILON);
    }

    @Test
    public void missingFrameIsNull() {
        SpriteSet set = SpriteSet.single(new SpriteSource() {
            @Override
            public float[] frame(String name) {
                return null;
            }
        }, "dust");
        assertNull(set.first());
    }

    @Test
    public void weatherSpritesUseTheSharedFrameNames() {
        WeatherSprites sprites = new WeatherSprites(new FakeSource());
        assertEquals(AtlasFrames.SNOW_FLAKES, sprites.snowFlakes().size());
        assertEquals(AtlasFrames.RIPPLE_FRAMES, sprites.ripples().size());
        assertEquals(AtlasFrames.DROP_VARIANTS, sprites.drops().size());
        assertEquals(AtlasFrames.RAIN_VARIANTS, sprites.grainyRain().size());
        assertNotNull(sprites.dust().first());
        assertNotNull(sprites.rainLine().first());
    }

    /** Gives every name a distinct uv rectangle. */
    static final class FakeSource implements SpriteSource {
        private final Map<String, float[]> frames = new HashMap<String, float[]>();

        @Override
        public float[] frame(String name) {
            float[] uv = frames.get(name);
            if (uv == null) {
                float u = frames.size();
                uv = new float[] { u, 0.0f, u + 1.0f, 1.0f };
                frames.put(name, uv);
            }
            return uv;
        }

        float minU(String name) {
            return frame(name)[0];
        }
    }
}
