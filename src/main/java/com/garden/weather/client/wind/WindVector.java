package com.garden.weather.client.wind;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Horizontal wind in blocks per tick. Mutable and reusable: hot paths keep
 * one instance and refill it instead of allocating an array per sample.
 */
@SideOnly(Side.CLIENT)
public final class WindVector {

    private float x;
    private float z;

    void set(float x, float z) {
        this.x = x;
        this.z = z;
    }

    public float x() {
        return x;
    }

    public float z() {
        return z;
    }

    public void scale(float factor) {
        x *= factor;
        z *= factor;
    }

    public float length() {
        return (float) Math.sqrt(x * x + z * z);
    }
}
