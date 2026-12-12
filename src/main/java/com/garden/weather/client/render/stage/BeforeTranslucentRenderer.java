package com.garden.weather.client.render.stage;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Draws world-space effects that lie behind translucent terrain (glass, water)
 * so that terrain blends over them instead of being painted over.
 */
@SideOnly(Side.CLIENT)
public interface BeforeTranslucentRenderer {

    void renderBeforeTranslucent(float partialTicks);
}
