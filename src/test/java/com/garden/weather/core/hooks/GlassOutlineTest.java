package com.garden.weather.core.hooks;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class GlassOutlineTest {
    private static final float PIXEL = 1f / 16f;
    private static final int HALF_ALPHA = 128;
    private static final int RIM_ALPHA = 255;
    private static final int ALPHA_SHIFT = 24;

    @Test
    public void connectedFaceKeepsItsOriginalUvsAndHalfOpacity() {
        GlassOutline outline = build(0f, 1f, 0);

        assertEquals(4, outline.count);
        assertEquals(0f, value(outline, 0, 3), 0f);
        assertEquals(1f, value(outline, 1, 3), 0f);
        assertEquals(128, alpha(outline, 0));
    }

    @Test
    public void adjoiningOuterStripsAreOnePixelAndDoNotOverlapAtTheCorner() {
        GlassOutline outline = build(0f, 1f, 1 | 8);

        assertEquals(16, outline.count);
        assertEquals(PIXEL, value(outline, 1, 0), 0f);
        assertEquals(PIXEL, value(outline, 1, 3), 0f);
        assertEquals(1f - PIXEL, value(outline, 2, 1), 0f);
        assertEquals(1f - PIXEL, value(outline, 2, 4), 0f);

        float opaqueArea = 0f;
        for (int quad = 0; quad < outline.count; quad += 4) {
            if (alpha(outline, quad) == 255) {
                opaqueArea += (value(outline, quad + 1, 0) - value(outline, quad, 0))
                        * (value(outline, quad + 3, 1) - value(outline, quad, 1));
            }
        }
        assertEquals(1f - (1f - PIXEL) * (1f - PIXEL), opaqueArea, 0f);
    }

    @Test
    public void connectedTextureSubquadDoesNotCreateAnExtraRim() {
        GlassOutline outline = build(0.25f, 0.75f, 1 | 2);

        assertEquals(4, outline.count);
        assertEquals(128, alpha(outline, 0));
        assertEquals(0.25f, value(outline, 0, 0), 0f);
        assertEquals(0f, value(outline, 0, 3), 0f);
        assertEquals(1f, value(outline, 1, 3), 0f);
    }

    private static GlassOutline build(float left, float right, int edges) {
        int[] source = new int[4 * GlassOutline.STRIDE];
        vertex(source, 0, left, 0f, 0f);
        vertex(source, 1, right, 0f, 1f);
        vertex(source, 2, right, 1f, 1f);
        vertex(source, 3, left, 1f, 0f);
        GlassOutline outline = new GlassOutline();
        outline.build(source, 0, 4, null, null, edges, HALF_ALPHA, RIM_ALPHA, true, false, ALPHA_SHIFT);
        return outline;
    }

    private static void vertex(int[] source, int vertex, float x, float y, float u) {
        int start = vertex * GlassOutline.STRIDE;
        source[start] = Float.floatToRawIntBits(x);
        source[start + 1] = Float.floatToRawIntBits(y);
        source[start + 3] = Float.floatToRawIntBits(u);
        source[start + 4] = Float.floatToRawIntBits(y);
        source[start + 5] = 0xFFFFFFFF;
    }

    private static float value(GlassOutline outline, int vertex, int component) {
        return Float.intBitsToFloat(outline.vertices[vertex * GlassOutline.STRIDE + component]);
    }

    private static int alpha(GlassOutline outline, int vertex) {
        return outline.vertices[vertex * GlassOutline.STRIDE + 5] >>> 24;
    }
}
