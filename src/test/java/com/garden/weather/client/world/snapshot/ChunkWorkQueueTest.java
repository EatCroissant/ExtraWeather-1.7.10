package com.garden.weather.client.world.snapshot;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ChunkWorkQueueTest {

    @Test
    public void aChunkIsQueuedOnce() {
        ChunkWorkQueue queue = new ChunkWorkQueue();
        ChunkColumns chunk = new ChunkColumns(0, 0);
        queue.offer(chunk);
        queue.offer(chunk);
        assertSame(chunk, queue.head());
        queue.finishHead();
        assertTrue(queue.isEmpty());
    }

    @Test
    public void headStaysUntilFinished() {
        ChunkWorkQueue queue = new ChunkWorkQueue();
        ChunkColumns first = new ChunkColumns(0, 0);
        ChunkColumns second = new ChunkColumns(1, 0);
        queue.offer(first);
        queue.offer(second);
        assertSame(first, queue.head());
        assertSame(first, queue.head());
        queue.finishHead();
        assertSame(second, queue.head());
    }

    @Test
    public void finishedChunkCanBeQueuedAgain() {
        ChunkWorkQueue queue = new ChunkWorkQueue();
        ChunkColumns chunk = new ChunkColumns(0, 0);
        queue.offer(chunk);
        queue.finishHead();
        queue.offer(chunk);
        assertFalse(queue.isEmpty());
    }

    @Test
    public void clearReleasesQueuedChunks() {
        ChunkWorkQueue queue = new ChunkWorkQueue();
        ChunkColumns chunk = new ChunkColumns(0, 0);
        queue.offer(chunk);
        queue.clear();
        assertTrue(queue.isEmpty());
        queue.offer(chunk);
        assertSame(chunk, queue.head());
    }
}
