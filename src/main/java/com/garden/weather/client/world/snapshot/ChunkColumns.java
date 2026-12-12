package com.garden.weather.client.world.snapshot;

import com.garden.weather.client.world.ChunkGeometry;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.PrecipitationType;

import java.util.BitSet;

/**
 * Both layers of one chunk.
 * Static layer (terrain): surface height, biome and top-block flags; built
 * once when the chunk arrives, then per column on block changes.
 * Dynamic layer (climate): precipitation type per column; recomputed from
 * the static layer when the climate epoch changes, without reading blocks.
 */
final class ChunkColumns {

    static final long NO_EPOCH = Long.MIN_VALUE;

    private static final byte FLAG_LIQUID_TOP = 1;
    private static final byte FLAG_SAND_TOP = 1 << 1;

    final int chunkX;
    final int chunkZ;

    private final short[] surface = new short[ChunkGeometry.COLUMNS];
    private final short[] biome = new short[ChunkGeometry.COLUMNS];
    private final byte[] flags = new byte[ChunkGeometry.COLUMNS];
    /** {@link net.minecraft.block.material.MapColor} index of the top block. */
    private final byte[] mapColor = new byte[ChunkGeometry.COLUMNS];
    private final byte[] precipitation = new byte[ChunkGeometry.COLUMNS];
    private final BitSet dirtyColumns = new BitSet(ChunkGeometry.COLUMNS);

    private boolean terrainValid;
    private long climateEpoch = NO_EPOCH;
    private boolean queued;
    private boolean workQueued;
    /** Columns already scanned by an unfinished full pass, in index order. */
    private int scanCursor;

    ChunkColumns(int chunkX, int chunkZ) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
    }

    // --- static layer -------------------------------------------------------

    void setTerrain(int index, int surfaceY, int biomeId, int mapColorIndex, boolean liquidTop, boolean sandTop) {
        surface[index] = (short) surfaceY;
        mapColor[index] = (byte) mapColorIndex;
        biome[index] = (short) biomeId;
        flags[index] = (byte) ((liquidTop ? FLAG_LIQUID_TOP : 0) | (sandTop ? FLAG_SAND_TOP : 0));
    }

    int surface(int index) {
        return isReady() ? surface[index] : WorldView.UNKNOWN_SURFACE;
    }

    /** Stored height regardless of readiness; for the classifier. */
    int rawSurface(int index) {
        return surface[index];
    }

    int biomeId(int index) {
        return biome[index];
    }

    int mapColorIndex(int index) {
        return mapColor[index];
    }

    boolean isLiquidTop(int index) {
        return (flags[index] & FLAG_LIQUID_TOP) != 0;
    }

    boolean isSandTop(int index) {
        return (flags[index] & FLAG_SAND_TOP) != 0;
    }

    boolean isTerrainValid() {
        return terrainValid;
    }

    /** Ends a full pass. Columns changed behind the cursor stay dirty. */
    void markTerrainValid() {
        terrainValid = true;
        scanCursor = 0;
    }

    /** Whole chunk changed (new chunk data): rescan everything. */
    void invalidateTerrain() {
        terrainValid = false;
        climateEpoch = NO_EPOCH;
        scanCursor = 0;
        dirtyColumns.clear();
    }

    int scanCursor() {
        return scanCursor;
    }

    void advanceScan(int cursor) {
        scanCursor = cursor;
    }

    void markColumnDirty(int index) {
        dirtyColumns.set(index);
    }

    BitSet dirtyColumns() {
        return dirtyColumns;
    }

    /** Guards against queueing the same chunk twice for column updates. */
    boolean tryQueue() {
        if (queued) return false;
        queued = true;
        return true;
    }

    void dequeued() {
        queued = false;
    }

    /** Guards against queueing the same chunk twice for a full pass. */
    boolean tryQueueWork() {
        if (workQueued) return false;
        workQueued = true;
        return true;
    }

    void workDequeued() {
        workQueued = false;
    }

    /** Some layer is missing or outdated for the epoch. */
    boolean needsWork(long epoch) {
        return !terrainValid || climateEpoch != epoch;
    }

    // --- dynamic layer ------------------------------------------------------

    void setPrecipitation(int index, PrecipitationType type) {
        precipitation[index] = (byte) type.ordinal();
    }

    PrecipitationType precipitation(int index) {
        return isReady() ? PrecipitationType.fromOrdinal(precipitation[index]) : PrecipitationType.NONE;
    }

    long climateEpoch() {
        return climateEpoch;
    }

    void markClimate(long epoch) {
        climateEpoch = epoch;
    }

    /** Both layers have been computed at least once. */
    boolean isReady() {
        return terrainValid && climateEpoch != NO_EPOCH;
    }
}
