package com.garden.weather.client.world.snapshot;

/** Callback over chunk coordinates. */
interface ChunkVisitor {

    void visit(int chunkX, int chunkZ);
}
