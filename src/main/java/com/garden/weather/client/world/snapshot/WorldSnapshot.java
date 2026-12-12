package com.garden.weather.client.world.snapshot;

import com.garden.weather.client.compat.SereneSeasonsCompat;
import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.world.ChunkGeometry;
import com.garden.weather.client.world.ChunkPresence;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.BiomeTraits;
import com.garden.weather.client.world.climate.PrecipitationType;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.MapColor;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.LongHashMap;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.function.IntSupplier;

/**
 * Weather snapshot of the chunks around the camera.
 *
 * Event driven: nothing is walked on a quiet tick. Work enters queues only when
 * - the camera moves to another chunk or the reach changes: chunks that
 *   entered the {@link SnapshotArea};
 * - chunk data arrives: that chunk (full pass);
 * - a block changes: its column;
 * - the climate epoch changes: every chunk of the area (classification only,
 *   from the stored static layer).
 * Queues are drained within {@link #TICK_BUDGET_NS}; the budget is checked
 * between portions of {@link #COLUMNS_PER_PORTION} columns and an
 * interrupted scan resumes from its cursor next tick.
 */
@SideOnly(Side.CLIENT)
public final class WorldSnapshot implements WorldView, WeatherSubsystem,
        TerrainChangeListener, ChunkPresence.Listener {

    /** Main-thread time the snapshot may spend per tick. */
    private static final long TICK_BUDGET_NS = 1_000_000L;
    /** Chunks scanned beyond the reach, so spawn compensation finds data. */
    private static final int MARGIN_CHUNKS = 1;
    private static final int MIN_REACH_BLOCKS = 1;
    /** Columns scanned between two budget checks: a sixteenth of a chunk. */
    private static final int COLUMNS_PER_PORTION = 16;
    private static final long NO_EPOCH = ChunkColumns.NO_EPOCH;

    private final ChunkPresence presence;
    /** Farthest distance, in blocks, at which weather reads the world. */
    private final IntSupplier reachBlocks;
    private final ColumnScanner scanner = new ColumnScanner();
    private final ClimateClassifier classifier;
    private final ClimateEpoch epoch;
    private final BlockChangeWatcher watcher = new BlockChangeWatcher(this);
    private final ArrayDeque<ChunkColumns> changedChunks = new ArrayDeque<ChunkColumns>();
    private final ChunkWorkQueue work = new ChunkWorkQueue();
    private final SnapshotArea area = new SnapshotArea();
    private final ChunkVisitor enqueue = this::enqueueIfPresent;

    private LongHashMap chunks = new LongHashMap();
    private WorldClient world;
    private long areaEpoch = NO_EPOCH;

    public WorldSnapshot(ChunkPresence presence, BiomeTraits traits, SereneSeasonsCompat seasons,
            IntSupplier reachBlocks) {
        this.presence = presence;
        this.epoch = new ClimateEpoch(seasons);
        this.reachBlocks = reachBlocks;
        this.classifier = new ClimateClassifier(traits);
        presence.addListener(this);
    }

    // --- WeatherSubsystem -----------------------------------------------------

    @Override
    public String name() {
        return "snapshot";
    }

    @Override
    public void tick(TickContext ctx) {
        bind(ctx.world());
        long currentEpoch = epoch.current(world);
        moveArea(ctx.view());
        followEpoch(currentEpoch);
        long deadline = System.nanoTime() + TICK_BUDGET_NS;
        if (!applyColumnChanges(deadline)) return;
        drainWork(currentEpoch, deadline);
    }

    @Override
    public void reset() {
        watcher.detach();
        world = null;
        dropAll();
    }

    // --- WorldView ------------------------------------------------------------

    @Override
    public boolean isKnown(int x, int z) {
        ChunkColumns columns = readyColumns(x, z);
        return columns != null;
    }

    @Override
    public PrecipitationType precipitation(int x, int z) {
        ChunkColumns columns = readyColumns(x, z);
        return columns == null ? PrecipitationType.NONE : columns.precipitation(index(x, z));
    }

    @Override
    public int surface(int x, int z) {
        ChunkColumns columns = readyColumns(x, z);
        return columns == null ? UNKNOWN_SURFACE : columns.surface(index(x, z));
    }

    @Override
    public BiomeGenBase biome(int x, int z) {
        ChunkColumns columns = readyColumns(x, z);
        return columns == null ? null : BiomeGenBase.getBiome(columns.biomeId(index(x, z)));
    }

    @Override
    public int surfaceColor(int x, int z) {
        ChunkColumns columns = readyColumns(x, z);
        if (columns == null) return NO_COLOR;
        int index = columns.mapColorIndex(index(x, z));
        return index == ColumnScanner.NO_MAP_COLOR ? NO_COLOR : MapColor.mapColorArray[index].colorValue;
    }

    @Override
    public boolean isLiquidSurface(int x, int z) {
        ChunkColumns columns = readyColumns(x, z);
        return columns != null && columns.isLiquidTop(index(x, z));
    }

    // --- change notifications -------------------------------------------------

    @Override
    public void onColumnChanged(int x, int z) {
        ChunkColumns columns = get(ChunkGeometry.chunk(x), ChunkGeometry.chunk(z));
        if (columns == null) return;
        int index = index(x, z);
        if (columns.isTerrainValid()) {
            columns.markColumnDirty(index);
            if (columns.tryQueue()) changedChunks.add(columns);
        } else if (index < columns.scanCursor()) {
            // Already passed by the unfinished scan: picked up when it completes.
            columns.markColumnDirty(index);
        }
    }

    @Override
    public void onAreaChanged(int minX, int minZ, int maxX, int maxZ) {
        if (minX == maxX && minZ == maxZ) {
            onColumnChanged(minX, minZ);
            return;
        }
        for (int cz = ChunkGeometry.chunk(minZ); cz <= ChunkGeometry.chunk(maxZ); cz++) {
            for (int cx = ChunkGeometry.chunk(minX); cx <= ChunkGeometry.chunk(maxX); cx++) {
                ChunkColumns columns = get(cx, cz);
                if (columns != null) columns.invalidateTerrain();
                enqueueIfPresent(cx, cz);
            }
        }
    }

    @Override
    public void onChunkLoaded(int chunkX, int chunkZ) {
        enqueueIfPresent(chunkX, chunkZ);
    }

    @Override
    public void onChunkUnloaded(int chunkX, int chunkZ) {
        chunks.remove(ChunkCoordIntPair.chunkXZ2Int(chunkX, chunkZ));
    }

    @Override
    public void onAllChunksCleared() {
        dropAll();
    }

    // --- internals ------------------------------------------------------------

    private void bind(WorldClient target) {
        if (target == world) return;
        world = target;
        dropAll();
        watcher.attach(target);
    }

    private void dropAll() {
        chunks = new LongHashMap();
        for (ChunkColumns columns : changedChunks) columns.dequeued();
        changedChunks.clear();
        work.clear();
        area.clear();
        areaEpoch = NO_EPOCH;
    }

    /** @return false when the budget ran out. */
    private boolean applyColumnChanges(long deadline) {
        while (!changedChunks.isEmpty()) {
            ChunkColumns columns = changedChunks.poll();
            columns.dequeued();
            if (columns.isTerrainValid() && get(columns.chunkX, columns.chunkZ) == columns) {
                rescanColumns(columns);
            }
            if (System.nanoTime() > deadline) return false;
        }
        return true;
    }

    private void rescanColumns(ChunkColumns columns) {
        BitSet dirty = columns.dirtyColumns();
        Chunk chunk = world.getChunkFromChunkCoords(columns.chunkX, columns.chunkZ);
        for (int index = dirty.nextSetBit(0); index >= 0; index = dirty.nextSetBit(index + 1)) {
            scanner.scanColumn(world, chunk, columns, index & ChunkGeometry.MASK, index >> ChunkGeometry.SHIFT);
            classifier.classifyColumn(world, columns, index);
        }
        dirty.clear();
    }

    private void moveArea(Entity view) {
        int radius = ceilDiv(Math.max(MIN_REACH_BLOCKS, reachBlocks.getAsInt()), ChunkGeometry.SIZE) + MARGIN_CHUNKS;
        area.moveTo(ChunkGeometry.chunk((int) Math.floor(view.posX)),
                ChunkGeometry.chunk((int) Math.floor(view.posZ)), radius, enqueue);
    }

    /** A new climate epoch outdates the dynamic layer of the whole area, once. */
    private void followEpoch(long currentEpoch) {
        if (currentEpoch == areaEpoch) return;
        areaEpoch = currentEpoch;
        area.forEach(enqueue);
    }

    /** Queues a full pass for an arrived chunk inside the area. */
    private void enqueueIfPresent(int cx, int cz) {
        if (world == null || !area.contains(cx, cz) || !presence.hasChunk(cx, cz)) return;
        ChunkColumns columns = getOrCreate(cx, cz);
        if (columns.needsWork(areaEpoch)) work.offer(columns);
    }

    private void drainWork(long currentEpoch, long deadline) {
        while (!work.isEmpty()) {
            ChunkColumns columns = work.head();
            boolean current = get(columns.chunkX, columns.chunkZ) == columns
                    && area.contains(columns.chunkX, columns.chunkZ);
            if (current && !advance(columns, currentEpoch, deadline)) return;
            work.finishHead();
            if (System.nanoTime() > deadline) return;
        }
    }

    /**
     * Continues the full pass of one chunk: terrain from its cursor, then
     * classification. @return false when the budget ran out mid-scan.
     */
    private boolean advance(ChunkColumns columns, long currentEpoch, long deadline) {
        if (!columns.isTerrainValid()) {
            Chunk chunk = world.getChunkFromChunkCoords(columns.chunkX, columns.chunkZ);
            int cursor = columns.scanCursor();
            while (cursor < ChunkGeometry.COLUMNS) {
                int end = Math.min(ChunkGeometry.COLUMNS, cursor + COLUMNS_PER_PORTION);
                for (int index = cursor; index < end; index++) {
                    scanner.scanColumn(world, chunk, columns, index & ChunkGeometry.MASK, index >> ChunkGeometry.SHIFT);
                }
                cursor = end;
                columns.advanceScan(cursor);
                if (cursor < ChunkGeometry.COLUMNS && System.nanoTime() > deadline) return false;
            }
            columns.markTerrainValid();
            if (!columns.dirtyColumns().isEmpty() && columns.tryQueue()) changedChunks.add(columns);
        }
        if (columns.climateEpoch() != currentEpoch) classifier.classifyChunk(world, columns, currentEpoch);
        return true;
    }

    private ChunkColumns readyColumns(int x, int z) {
        ChunkColumns columns = get(ChunkGeometry.chunk(x), ChunkGeometry.chunk(z));
        return columns != null && columns.isReady() ? columns : null;
    }

    private ChunkColumns get(int cx, int cz) {
        return (ChunkColumns) chunks.getValueByKey(ChunkCoordIntPair.chunkXZ2Int(cx, cz));
    }

    private ChunkColumns getOrCreate(int cx, int cz) {
        ChunkColumns columns = get(cx, cz);
        if (columns == null) {
            columns = new ChunkColumns(cx, cz);
            chunks.add(ChunkCoordIntPair.chunkXZ2Int(cx, cz), columns);
        }
        return columns;
    }

    private static int index(int x, int z) {
        return ChunkGeometry.columnIndex(ChunkGeometry.local(x), ChunkGeometry.local(z));
    }

    private static int ceilDiv(int value, int divisor) {
        return (value + divisor - 1) / divisor;
    }
}
