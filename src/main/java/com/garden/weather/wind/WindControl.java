package com.garden.weather.wind;

import net.minecraft.world.World;

/** The authoritative (server) wind: readable and changeable. Server thread only. */
public interface WindControl extends WindStateSource {

    /** Fixed direction and speed for the whole dimension, saved and synced to its players. */
    void setOverride(World world, float angleRadians, float speed);

    /** Back to the natural wind. */
    void clearOverride(World world);
}
