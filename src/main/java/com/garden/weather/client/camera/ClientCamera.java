package com.garden.weather.client.camera;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;

/**
 * Camera position as of the current client tick, for distance checks of
 * particles and emitters. Rendering interpolates its own camera.
 *
 * Written on the main thread before the particle step is launched; the
 * worker reads it during the step and the launch orders the two.
 */
@SideOnly(Side.CLIENT)
public final class ClientCamera {

    private double x;
    private double y;
    private double z;

    public void update(Entity view) {
        if (view == null) return;
        x = view.posX;
        y = view.posY;
        z = view.posZ;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    /** Squared horizontal distance from the camera to a point. */
    public double horizontalDistanceSq(double px, double pz) {
        double dx = px - x;
        double dz = pz - z;
        return dx * dx + dz * dz;
    }
}
