package com.garden.weather.client.world.snapshot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class ChunkRingTest {

    private static final int RADIUS = 6;

    @Test
    public void zeroRadiusHoldsOnlyTheCentre() {
        ChunkRing ring = new ChunkRing(0);
        assertEquals(1, ring.size());
        assertEquals(0, ring.offsetX(0));
        assertEquals(0, ring.offsetZ(0));
    }

    @Test
    public void offsetsAreSortedNearestFirst() {
        ChunkRing ring = new ChunkRing(RADIUS);
        int previous = -1;
        for (int i = 0; i < ring.size(); i++) {
            int distanceSq = distanceSq(ring.offsetX(i), ring.offsetZ(i));
            assertTrue("offset " + i + " is nearer than its predecessor", distanceSq >= previous);
            previous = distanceSq;
        }
    }

    @Test
    public void ringIsExactlyTheDisc() {
        ChunkRing ring = new ChunkRing(RADIUS);
        Set<Long> seen = new HashSet<Long>();
        for (int i = 0; i < ring.size(); i++) {
            assertTrue(ChunkRing.contains(ring.offsetX(i), ring.offsetZ(i), RADIUS));
            assertTrue("duplicate offset", seen.add(key(ring.offsetX(i), ring.offsetZ(i))));
        }
        int expected = 0;
        for (int dz = -RADIUS; dz <= RADIUS; dz++) {
            for (int dx = -RADIUS; dx <= RADIUS; dx++) {
                if (ChunkRing.contains(dx, dz, RADIUS)) expected++;
            }
        }
        assertEquals(expected, ring.size());
    }

    static long key(int x, int z) {
        return ((long) x << Integer.SIZE) ^ (z & 0xFFFFFFFFL);
    }

    private static int distanceSq(int dx, int dz) {
        return dx * dx + dz * dz;
    }
}
