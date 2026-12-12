package com.garden.weather.client.weather.spawn;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * One accepted spawn sample handed from the sampler to an emitter. Reused
 * between samples: emitters read it and must not keep it.
 */
@SideOnly(Side.CLIENT)
final class SpawnColumn {

    double x;
    double y;
    double z;
    int columnX;
    int columnZ;
    /** Snapshot surface of the column; particles start above it unless the emitter says otherwise. */
    int surface;
    /** Biome humidity of the column, scales the number of particles. */
    float humidity;

    void set(double x, double y, double z, int columnX, int columnZ, int surface, float humidity) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.columnX = columnX;
        this.columnZ = columnZ;
        this.surface = surface;
        this.humidity = humidity;
    }
}
