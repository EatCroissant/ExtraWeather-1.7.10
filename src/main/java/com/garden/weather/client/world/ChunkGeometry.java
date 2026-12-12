package com.garden.weather.client.world;

/** Block/chunk coordinate constants of Minecraft 1.7.10 and conversions between them. */
public final class ChunkGeometry {

    /** log2 of the chunk width. */
    public static final int SHIFT = 4;
    /** Chunk width and depth in blocks. */
    public static final int SIZE = 1 << SHIFT;
    /** Mask of the block coordinate inside its chunk. */
    public static final int MASK = SIZE - 1;
    /** Block columns per chunk. */
    public static final int COLUMNS = SIZE * SIZE;
    /** Vanilla 1.7.10 build limit: blocks live in [0, WORLD_HEIGHT). */
    public static final int WORLD_HEIGHT = 256;

    public static int chunk(int block) {
        return block >> SHIFT;
    }

    public static int local(int block) {
        return block & MASK;
    }

    /** Index of a column inside per-chunk arrays of {@link #COLUMNS} entries. */
    public static int columnIndex(int localX, int localZ) {
        return (localZ << SHIFT) | localX;
    }

    public static boolean isInsideHeight(int y) {
        return y >= 0 && y < WORLD_HEIGHT;
    }

    private ChunkGeometry() {
    }
}
