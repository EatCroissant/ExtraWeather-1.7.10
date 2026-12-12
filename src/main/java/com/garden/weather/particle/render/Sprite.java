package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.util.IIcon;

/** UV rectangle of one frame in a texture. */
@SideOnly(Side.CLIENT)
public final class Sprite {

    /** Layout of the uv arrays produced by {@code DynamicAtlas.frame}. */
    private static final int MIN_U = 0, MIN_V = 1, MAX_U = 2, MAX_V = 3;

    final float minU, minV, maxU, maxV;

    private Sprite(float minU, float minV, float maxU, float maxV) {
        this.minU = minU;
        this.minV = minV;
        this.maxU = maxU;
        this.maxV = maxV;
    }

    /** From an atlas uv array; null stays null (atlas failed to build). */
    static Sprite of(float[] uv) {
        return uv == null ? null : new Sprite(uv[MIN_U], uv[MIN_V], uv[MAX_U], uv[MAX_V]);
    }

    public static Sprite of(IIcon icon) {
        return icon == null ? null : new Sprite(icon.getMinU(), icon.getMinV(), icon.getMaxU(), icon.getMaxV());
    }

    public float u(float fraction) {
        return minU + (maxU - minU) * fraction;
    }

    public float v(float fraction) {
        return minV + (maxV - minV) * fraction;
    }
}
