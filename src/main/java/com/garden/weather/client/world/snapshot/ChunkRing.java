package com.garden.weather.client.world.snapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Chunk offsets inside a radius, nearest first: the build order of the snapshot. */
final class ChunkRing {

    final int radius;
    private final int[] offsetX;
    private final int[] offsetZ;

    ChunkRing(int radius) {
        this.radius = radius;
        List<int[]> offsets = new ArrayList<int[]>();
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (contains(dx, dz, radius)) offsets.add(new int[] { dx, dz });
            }
        }
        Collections.sort(offsets, new Comparator<int[]>() {
            @Override
            public int compare(int[] a, int[] b) {
                return (a[0] * a[0] + a[1] * a[1]) - (b[0] * b[0] + b[1] * b[1]);
            }
        });
        offsetX = new int[offsets.size()];
        offsetZ = new int[offsets.size()];
        for (int i = 0; i < offsets.size(); i++) {
            offsetX[i] = offsets.get(i)[0];
            offsetZ[i] = offsets.get(i)[1];
        }
    }

    /** Whether the offset lies inside the disc of the radius. */
    static boolean contains(int dx, int dz, int radius) {
        return dx * dx + dz * dz <= radius * radius;
    }

    int size() {
        return offsetX.length;
    }

    int offsetX(int i) {
        return offsetX[i];
    }

    int offsetZ(int i) {
        return offsetZ[i];
    }
}
