package com.garden.weather.client.world.snapshot;

import java.util.ArrayDeque;

/**
 * Chunks waiting for a full pass: terrain scan, classification or both.
 * Each chunk is queued at most once; the head stays queued until its pass
 * is finished, so a scan interrupted by the tick budget resumes next tick.
 */
final class ChunkWorkQueue {

    private final ArrayDeque<ChunkColumns> queue = new ArrayDeque<ChunkColumns>();

    void offer(ChunkColumns columns) {
        if (columns.tryQueueWork()) queue.add(columns);
    }

    boolean isEmpty() {
        return queue.isEmpty();
    }

    ChunkColumns head() {
        return queue.peek();
    }

    void finishHead() {
        queue.poll().workDequeued();
    }

    void clear() {
        for (ChunkColumns columns : queue) columns.workDequeued();
        queue.clear();
    }
}
