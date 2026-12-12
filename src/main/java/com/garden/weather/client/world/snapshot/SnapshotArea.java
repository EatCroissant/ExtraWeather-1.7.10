package com.garden.weather.client.world.snapshot;

/**
 * Chunk disc the snapshot keeps current: centre chunk plus radius. Moving it
 * reports only the chunks that entered, so a camera staying inside one chunk
 * costs nothing and a step to the next chunk costs one ring edge.
 */
final class SnapshotArea {

    private ChunkRing ring;
    private boolean placed;
    private int centerX;
    private int centerZ;

    /**
     * Moves the area to the chunk {@code (chunkX, chunkZ)} with the given
     * radius and visits the chunks that were not inside it before, nearest first.
     * @return whether the area changed
     */
    boolean moveTo(int chunkX, int chunkZ, int radius, ChunkVisitor entered) {
        if (placed && chunkX == centerX && chunkZ == centerZ && ring.radius == radius) return false;
        ChunkRing previous = placed ? ring : null;
        int previousX = centerX;
        int previousZ = centerZ;
        if (ring == null || ring.radius != radius) ring = new ChunkRing(radius);
        centerX = chunkX;
        centerZ = chunkZ;
        placed = true;
        for (int i = 0; i < ring.size(); i++) {
            int cx = chunkX + ring.offsetX(i);
            int cz = chunkZ + ring.offsetZ(i);
            if (previous == null || !inside(cx - previousX, cz - previousZ, previous.radius)) {
                entered.visit(cx, cz);
            }
        }
        return true;
    }

    boolean contains(int chunkX, int chunkZ) {
        return placed && inside(chunkX - centerX, chunkZ - centerZ, ring.radius);
    }

    /** Visits every chunk of the area, nearest first. */
    void forEach(ChunkVisitor visitor) {
        if (!placed) return;
        for (int i = 0; i < ring.size(); i++) {
            visitor.visit(centerX + ring.offsetX(i), centerZ + ring.offsetZ(i));
        }
    }

    /** Forgets the position: the next move reports the whole area as entered. */
    void clear() {
        placed = false;
    }

    private static boolean inside(int dx, int dz, int radius) {
        return ChunkRing.contains(dx, dz, radius);
    }
}
