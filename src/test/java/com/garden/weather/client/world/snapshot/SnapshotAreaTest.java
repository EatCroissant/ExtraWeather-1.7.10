package com.garden.weather.client.world.snapshot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class SnapshotAreaTest {

    private static final int RADIUS = 4;

    @Test
    public void firstMoveVisitsTheWholeArea() {
        SnapshotArea area = new SnapshotArea();
        Recorder entered = new Recorder();
        assertTrue(area.moveTo(0, 0, RADIUS, entered));
        assertEquals(new ChunkRing(RADIUS).size(), entered.chunks.size());
    }

    @Test
    public void stayingInPlaceCostsNothing() {
        SnapshotArea area = new SnapshotArea();
        area.moveTo(0, 0, RADIUS, new Recorder());
        Recorder entered = new Recorder();
        assertFalse(area.moveTo(0, 0, RADIUS, entered));
        assertTrue(entered.chunks.isEmpty());
    }

    @Test
    public void oneStepVisitsOnlyTheNewEdge() {
        SnapshotArea area = new SnapshotArea();
        area.moveTo(0, 0, RADIUS, new Recorder());
        Recorder entered = new Recorder();
        area.moveTo(1, 0, RADIUS, entered);

        assertFalse(entered.chunks.isEmpty());
        for (long chunk : entered.chunks) {
            int x = (int) (chunk >> Integer.SIZE);
            int z = (int) chunk;
            assertTrue("entered chunk must be inside the new area", area.contains(x, z));
            assertFalse("entered chunk was already inside the old area",
                    ChunkRing.contains(x, z, RADIUS));
        }
        // Every chunk of the new area is either old or reported as entered.
        Recorder all = new Recorder();
        area.forEach(all);
        for (long chunk : all.chunks) {
            int x = (int) (chunk >> Integer.SIZE);
            int z = (int) chunk;
            assertTrue(ChunkRing.contains(x, z, RADIUS) || entered.chunks.contains(chunk));
        }
    }

    @Test
    public void clearForgetsThePosition() {
        SnapshotArea area = new SnapshotArea();
        area.moveTo(0, 0, RADIUS, new Recorder());
        area.clear();
        assertFalse(area.contains(0, 0));
        Recorder entered = new Recorder();
        assertTrue(area.moveTo(0, 0, RADIUS, entered));
        assertEquals(new ChunkRing(RADIUS).size(), entered.chunks.size());
    }

    private static final class Recorder implements ChunkVisitor {
        final Set<Long> chunks = new HashSet<Long>();

        @Override
        public void visit(int chunkX, int chunkZ) {
            chunks.add(ChunkRingTest.key(chunkX, chunkZ));
        }
    }
}
