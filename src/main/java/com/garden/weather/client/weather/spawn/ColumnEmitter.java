package com.garden.weather.client.weather.spawn;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.world.climate.PrecipitationType;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Spawns the particles of one precipitation type at the columns the
 * {@link PrecipitationSampler} picked. The fall model tells the sampler how
 * far upwind to place the sample so that it lands where it was sampled.
 */
@SideOnly(Side.CLIENT)
interface ColumnEmitter {

    PrecipitationType type();

    /** Evaluated once per tick before sampling; inactive emitters get no samples. */
    boolean isActive(TickContext ctx);

    /** Rain and snow start above the column surface only: none under roofs or in caves. */
    boolean startsAboveSurface();

    /** Blocks per tick, for the wind lead. */
    double fallSpeed();

    /** Wind strength the particles of this type feel. */
    float windStrength(boolean storm);

    void emit(SpawnColumn column);
}
