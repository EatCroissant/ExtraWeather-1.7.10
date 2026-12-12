package com.garden.weather.wind;

import net.minecraft.world.World;

/** Where the wind state of a world comes from: the server's own, or the synced copy on a client. */
public interface WindStateSource {

    /** Never null. */
    WindState state(World world);
}
