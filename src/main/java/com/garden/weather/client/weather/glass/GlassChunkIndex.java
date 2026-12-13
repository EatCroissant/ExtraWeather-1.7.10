package com.garden.weather.client.weather.glass;

import com.garden.weather.client.world.ChunkGeometry;
import com.garden.weather.client.world.ChunkPresence;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Compact per-chunk glass positions. Only received chunks can supply render data. */
final class GlassChunkIndex implements ChunkPresence.Listener {
    static final int RADIUS = 8;
    private static final int CHUNKS_PER_TICK = 3;
    private static final long WORK_BUDGET_NANOS = TimeUnit.MILLISECONDS.toNanos(1);
    private static final int REFRESH_TICKS = 160;
    private static final int DIGEST_BYTES = 32;
    private static final int MAX_INDEX_BYTES = ChunkGeometry.COLUMNS * ChunkGeometry.WORLD_HEIGHT / Byte.SIZE;
    private static final int FORMAT = 0x45574701;
    private static final int[][] OFFSETS = offsets();

    private final ChunkPresence presence;
    private final Map<Long, Group> groups = new HashMap<>();
    private final BitSet glassIds = new BitSet(4096);
    private final Semaphore verificationSlots = new Semaphore(CHUNKS_PER_TICK);
    private final ThreadPoolExecutor disk = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(64), task -> {
                Thread thread = new Thread(task, "ExtraWeather glass cache");
                thread.setDaemon(true);
                return thread;
            });
    private Path directory;
    private Group buildingGroup;
    private GeometryBuild geometryBuild;

    GlassChunkIndex(ChunkPresence presence) {
        this.presence = presence;
        presence.addListener(this);
        disk.allowCoreThreadTimeOut(true);
    }

    void bind(WorldClient world) {
        Minecraft mc = Minecraft.getMinecraft();
        ServerData server = mc.func_147104_D();
        String scope = null;
        if (mc.getIntegratedServer() != null) {
            scope = "save/" + mc.getIntegratedServer().getFolderName();
        } else if (server != null) {
            scope = "server/" + server.serverIP;
        } else if (mc.getNetHandler() != null && mc.getNetHandler().getNetworkManager().getSocketAddress() != null) {
            scope = "server/" + mc.getNetHandler().getNetworkManager().getSocketAddress();
        }
        directory = scope == null ? null : mc.mcDataDir.toPath().resolve("particlerain").resolve("glass-cache")
                .resolve(hex(sha256().digest(scope.getBytes(StandardCharsets.UTF_8))))
                .resolve(Integer.toString(world.provider.dimensionId));
        glassIds.clear();
        for (int id = 0; id < 4096; id++) {
            Block block = Block.getBlockById(id);
            if (block != null && GlassSurface.supports(block)) glassIds.set(id);
        }
    }

    void clear() {
        onAllChunksCleared();
        directory = null;
    }

    @Override
    public void onChunkLoaded(int chunkX, int chunkZ) {
        refreshNeighbors(chunkX, chunkZ);
    }

    @Override
    public void onChunkUnloaded(int chunkX, int chunkZ) {
        groups.remove(ChunkCoordIntPair.chunkXZ2Int(chunkX, chunkZ));
        refreshNeighbors(chunkX, chunkZ);
    }

    @Override
    public void onAllChunksCleared() {
        groups.clear();
        cancelGeometryBuild();
    }

    interface RendererData {
        GeometryBuild begin(BitSet positions, Map<Long, GlassSurface> previous);
    }

    interface GeometryBuild {
        boolean advance(Chunk chunk, long deadline);

        Map<Long, GlassSurface> surfaces();
    }

    private void refreshNeighbors(int chunkX, int chunkZ) {
        for (int z = chunkZ - 1; z <= chunkZ + 1; z++) {
            for (int x = chunkX - 1; x <= chunkX + 1; x++) {
                Group group = groups.get(ChunkCoordIntPair.chunkXZ2Int(x, z));
                if (group != null) {
                    group.refreshAt = 0;
                    group.verification = null;
                    if (group == buildingGroup) cancelGeometryBuild();
                }
            }
        }
    }

    void tick(WorldClient world, int centerX, int centerZ, long tick, RendererData rendererData) {
        groups.values().removeIf(group -> Math.abs(group.x - centerX) > RADIUS
                || Math.abs(group.z - centerZ) > RADIUS || !presence.hasChunk(group.x, group.z));

        int refreshed = 0;
        long deadline = System.nanoTime() + WORK_BUDGET_NANOS;
        if (buildingGroup != null) {
            long key = ChunkCoordIntPair.chunkXZ2Int(buildingGroup.x, buildingGroup.z);
            if (groups.get(key) != buildingGroup) {
                cancelGeometryBuild();
            } else {
                Chunk chunk = world.getChunkFromChunkCoords(buildingGroup.x, buildingGroup.z);
                if (!advanceGeometry(chunk, tick, deadline)) return;
                refreshed++;
            }
        }

        int started = 0;
        int submitted = 0;
        for (int[] offset : OFFSETS) {
            if (System.nanoTime() >= deadline) break;
            int x = centerX + offset[0], z = centerZ + offset[1];
            if (!presence.hasChunk(x, z)) continue;
            long key = ChunkCoordIntPair.chunkXZ2Int(x, z);
            Group group = groups.get(key);
            if (group == null) {
                if (started == CHUNKS_PER_TICK) continue;
                Path path = directory == null ? null : directory.resolve(x + "." + z + ".bin");
                group = new Group(x, z, path);
                groups.put(key, group);
                group.pending = load(path);
                started++;
            }
            if (tick < group.refreshAt || group.pending != null && !group.pending.isDone()) continue;
            if (group.pending != null) {
                group.index = group.pending.getNow(null);
                group.pending = null;
            }
            if (group.verification == null) {
                if (submitted < CHUNKS_PER_TICK && verifyInBackground(world, group)) submitted++;
                continue;
            }
            if (!group.verification.isDone()) continue;
            Index checked = group.verification.getNow(null);
            group.verification = null;
            if (checked != group.index && (!checked.positions.isEmpty()
                    || group.index != null && !group.index.positions.isEmpty())) save(group.path, checked);
            group.index = checked;

            Chunk chunk = world.getChunkFromChunkCoords(x, z);
            buildingGroup = group;
            geometryBuild = rendererData.begin(group.index.positions, group.surfaces);
            if (!advanceGeometry(chunk, tick, deadline)) return;
            if (++refreshed == CHUNKS_PER_TICK) break;
        }
    }

    private boolean advanceGeometry(Chunk chunk, long tick, long deadline) {
        if (!geometryBuild.advance(chunk, deadline)) return false;
        buildingGroup.surfaces = geometryBuild.surfaces();
        buildingGroup.refreshAt = tick + REFRESH_TICKS;
        cancelGeometryBuild();
        return true;
    }

    private void cancelGeometryBuild() {
        buildingGroup = null;
        geometryBuild = null;
    }

    private boolean verifyInBackground(WorldClient world, Group group) {
        if (!verificationSlots.tryAcquire()) return false;
        try {
            Chunk chunk = world.getChunkFromChunkCoords(group.x, group.z);
            byte[][] blockIds = copyBlockIds(chunk);
            BitSet supported = (BitSet) glassIds.clone();
            Index cached = group.index;
            group.verification = CompletableFuture.supplyAsync(() -> verify(blockIds, supported, cached), disk)
                    .whenComplete((index, error) -> verificationSlots.release());
            return true;
        } catch (RejectedExecutionException busy) {
            verificationSlots.release();
            return false;
        } catch (RuntimeException error) {
            verificationSlots.release();
            throw error;
        }
    }

    GlassSurface surfaceAt(int x, int y, int z) {
        Group group = groupAt(x, z);
        return group == null ? null : group.surfaces.get(GlassWeather.key(x, y, z));
    }

    void remember(GlassSurface surface, int capacity) {
        Group group = groupAt(surface.x, surface.z);
        if (group == null) return;
        long key = GlassWeather.key(surface.x, surface.y, surface.z);
        if (group.surfaces.size() < capacity || group.surfaces.containsKey(key)) group.surfaces.put(key, surface);
    }

    void forget(GlassSurface surface) {
        Group group = groupAt(surface.x, surface.z);
        if (group == null) return;
        group.surfaces.remove(GlassWeather.key(surface.x, surface.y, surface.z));
        refreshNeighbors(group.x, group.z);
    }

    private Group groupAt(int x, int z) {
        return groups.get(ChunkCoordIntPair.chunkXZ2Int(ChunkGeometry.chunk(x), ChunkGeometry.chunk(z)));
    }

    void collect(WorldClient world, List<GlassSurface> output, Map<Long, GlassSurface> nearby,
            Consumer<GlassSurface> advance) {
        for (Group group : groups.values()) {
            Iterator<Map.Entry<Long, GlassSurface>> iterator = group.surfaces.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Long, GlassSurface> entry = iterator.next();
                GlassSurface surface = entry.getValue();
                if (world.getBlock(surface.x, surface.y, surface.z) != surface.block) {
                    iterator.remove();
                    refreshNeighbors(group.x, group.z);
                } else if (!nearby.containsKey(entry.getKey())) {
                    advance.accept(surface);
                    output.add(surface);
                }
            }
        }
    }

    /** Chunk storage changes on the client thread. The worker receives only copies of the ID arrays. */
    private static byte[][] copyBlockIds(Chunk chunk) {
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        byte[][] sectionsByIdBytes = new byte[sections.length * 2][];
        for (int section = 0; section < sections.length; section++) {
            ExtendedBlockStorage storage = sections[section];
            if (storage == null || storage.isEmpty()) continue;
            sectionsByIdBytes[section * 2] = storage.getBlockLSBArray().clone();
            if (storage.getBlockMSBArray() != null) {
                sectionsByIdBytes[section * 2 + 1] = storage.getBlockMSBArray().data.clone();
            }
        }
        return sectionsByIdBytes;
    }

    static Index verify(byte[][] blockIds, BitSet glassIds, Index cached) {
        MessageDigest digest = sha256();
        digest.update(glassIds.toByteArray());
        for (int i = 0; i < blockIds.length; i += 2) {
            byte[] low = blockIds[i];
            byte[] high = blockIds[i + 1];
            digest.update((byte) (low == null ? 0 : high == null ? 1 : 2));
            if (low != null) digest.update(low);
            if (high != null) digest.update(high);
        }
        byte[] fingerprint = digest.digest();
        if (cached != null && Arrays.equals(cached.fingerprint, fingerprint)) return cached;

        BitSet positions = new BitSet();
        for (int i = 0; i < blockIds.length; i += 2) {
            if (blockIds[i] != null) indexSection(positions, glassIds, i / 2, blockIds[i], blockIds[i + 1]);
        }
        return new Index(fingerprint, positions);
    }

    static void indexSection(BitSet positions, BitSet glassIds, int section, byte[] low, byte[] high) {
        int base = section << 12;
        for (int offset = 0; offset < low.length; offset++) {
            int id = low[offset] & 255;
            if (high != null) id |= ((high[offset >> 1] >> ((offset & 1) * 4)) & 15) << 8;
            if (glassIds.get(id)) positions.set(base + offset);
        }
    }

    private CompletableFuture<Index> load(Path path) {
        if (path == null) return null;
        try {
            return CompletableFuture.supplyAsync(() -> read(path), disk);
        } catch (RejectedExecutionException busy) {
            return null;
        }
    }

    private void save(Path path, Index index) {
        if (path == null) return;
        try {
            disk.execute(() -> write(path, index));
        } catch (RejectedExecutionException busy) {
            // The live chunk already has a usable index.
        }
    }

    static Index read(Path path) {
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            if (input.readInt() != FORMAT) return null;
            byte[] fingerprint = new byte[DIGEST_BYTES];
            input.readFully(fingerprint);
            int length = input.readInt();
            if (length < 0 || length > MAX_INDEX_BYTES) return null;
            byte[] positions = new byte[length];
            input.readFully(positions);
            if (input.read() != -1) return null;
            return new Index(fingerprint, BitSet.valueOf(positions));
        } catch (IOException | SecurityException unavailable) {
            return null;
        }
    }

    static void write(Path path, Index index) {
        try {
            Files.createDirectories(path.getParent());
            Path temp = Files.createTempFile(path.getParent(), "glass-", ".tmp");
            try {
                byte[] positions = index.positions.toByteArray();
                try (DataOutputStream output = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
                    output.writeInt(FORMAT);
                    output.write(index.fingerprint);
                    output.writeInt(positions.length);
                    output.write(positions);
                }
                try {
                    Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | SecurityException unavailable) {
            // Cache files are optional and can always be rebuilt from the live chunk.
        }
    }

    private static int[][] offsets() {
        List<int[]> offsets = new ArrayList<>();
        for (int ring = 0; ring <= RADIUS; ring++) {
            for (int z = -ring; z <= ring; z++) {
                for (int x = -ring; x <= ring; x++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) == ring) offsets.add(new int[] {x, z});
                }
            }
        }
        return offsets.toArray(new int[offsets.size()][]);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            text.append(Character.forDigit((value & 255) >>> 4, 16));
            text.append(Character.forDigit(value & 15, 16));
        }
        return text.toString();
    }

    private static final class Group {
        final int x, z;
        final Path path;
        CompletableFuture<Index> pending;
        CompletableFuture<Index> verification;
        Index index;
        long refreshAt;
        Map<Long, GlassSurface> surfaces = new HashMap<>();

        Group(int x, int z, Path path) {
            this.x = x;
            this.z = z;
            this.path = path;
        }
    }

    static final class Index {
        final byte[] fingerprint;
        final BitSet positions;

        Index(byte[] fingerprint, BitSet positions) {
            this.fingerprint = fingerprint;
            this.positions = positions;
        }
    }
}
