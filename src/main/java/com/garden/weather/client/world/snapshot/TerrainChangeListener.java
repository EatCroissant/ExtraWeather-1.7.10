package com.garden.weather.client.world.snapshot;

/** Receives block changes of the client world, see {@link BlockChangeWatcher}. */
interface TerrainChangeListener {

    void onColumnChanged(int x, int z);

    /** A box of blocks changed, e.g. new chunk data from the server. */
    void onAreaChanged(int minX, int minZ, int maxX, int maxZ);
}
