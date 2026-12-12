package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.Tessellator;

/** {@link VertexSink} over the vanilla tessellator. */
@SideOnly(Side.CLIENT)
public final class TessellatorSink implements VertexSink {

    private final Tessellator tessellator;

    public TessellatorSink(Tessellator tessellator) {
        this.tessellator = tessellator;
    }

    @Override
    public void color(float red, float green, float blue, float alpha) {
        tessellator.setColorRGBA_F(red, green, blue, alpha);
    }

    @Override
    public void lightmap(int packed) {
        tessellator.setBrightness(packed);
    }

    @Override
    public void vertex(double x, double y, double z, float u, float v) {
        tessellator.addVertexWithUV(x, y, z, u, v);
    }
}
