package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Receives particle quads; colour and lightmap apply to the following vertices. */
@SideOnly(Side.CLIENT)
public interface VertexSink {

    void color(float red, float green, float blue, float alpha);

    void lightmap(int packed);

    void vertex(double x, double y, double z, float u, float v);
}
