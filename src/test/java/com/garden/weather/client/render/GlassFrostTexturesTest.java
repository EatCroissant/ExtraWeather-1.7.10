package com.garden.weather.client.render;

import java.awt.image.BufferedImage;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class GlassFrostTexturesTest {
    @Test
    public void compositePreservesClearPixelsAndBakesFrostIntoGlassAlpha() {
        BufferedImage glass = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        BufferedImage mask = new BufferedImage(64, 128, BufferedImage.TYPE_INT_ARGB);
        glass.setRGB(1, 0, 0x40102030);
        glass.setRGB(2, 0, 0xff000000);
        mask.setRGB(16, 0, 0xff8080ff);
        mask.setRGB(18, 0, 0xffffffff);

        BufferedImage composite = GlassFrostTextures.composite(glass, mask, 1, 0.5f);

        assertEquals(0x808080ff, composite.getRGB(0, 0));
        assertEquals(0x40102030, composite.getRGB(1, 0));
        assertEquals(0xff808080, composite.getRGB(2, 0));
    }
}
