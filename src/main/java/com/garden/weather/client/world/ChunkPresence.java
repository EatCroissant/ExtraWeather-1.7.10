package com.garden.weather.client.world;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.util.LongHashMap;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Which chunks the client has actually received from the server.
 *
 * Built only from Forge chunk events, so a lookup never touches the chunk
 * provider: on the client {@code chunkExists()} is always true and an
 * unknown coordinate resolves to the shared EmptyChunk, whose biome lookup
 * runs the client-side biome generator. A chunk that is not in this set
 * simply has no weather until the server sends it.
 *
 * {@code ChunkProviderClient.loadChunk} posts the Load event before the
 * packet fills the chunk; the fill happens in the same packet handler, so
 * data is complete by the next client tick, which is when weather reads it.
 */
@SideOnly(Side.CLIENT)
public final class ChunkPresence {

    /** Notified when chunks leave the client, so caches can drop them. */
    public interface Listener {
        void onChunkLoaded(int chunkX, int chunkZ);

        void onChunkUnloaded(int chunkX, int chunkZ);

        void onAllChunksCleared();
    }

    private final List<Listener> listeners = new ArrayList<Listener>();
    private World world;
    private LongHashMap chunks = new LongHashMap();

    public ChunkPresence() {
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    /** Whether the chunk with chunk coordinates (cx, cz) has arrived. */
    public boolean hasChunk(int cx, int cz) {
        return chunks.containsItem(ChunkCoordIntPair.chunkXZ2Int(cx, cz));
    }

    /** Whether the block column (x, z) lies in an arrived chunk. */
    public boolean hasColumn(int x, int z) {
        return hasChunk(ChunkGeometry.chunk(x), ChunkGeometry.chunk(z));
    }

    /** Same as {@link #hasColumn} plus the vertical world bounds. */
    public boolean hasBlock(int x, int y, int z) {
        return ChunkGeometry.isInsideHeight(y) && hasColumn(x, z);
    }

    public int size() {
        return chunks.getNumHashElements();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onChunkLoad(ChunkEvent.Load event) {
        if (!isClientWorld(event.world)) return;
        bind(event.world);
        Chunk chunk = event.getChunk();
        chunks.add(ChunkCoordIntPair.chunkXZ2Int(chunk.xPosition, chunk.zPosition), Boolean.TRUE);
        for (Listener listener : listeners) listener.onChunkLoaded(chunk.xPosition, chunk.zPosition);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onChunkUnload(ChunkEvent.Unload event) {
        if (event.world != world) return;
        Chunk chunk = event.getChunk();
        chunks.remove(ChunkCoordIntPair.chunkXZ2Int(chunk.xPosition, chunk.zPosition));
        for (Listener listener : listeners) listener.onChunkUnloaded(chunk.xPosition, chunk.zPosition);
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world == world) clear();
    }

    public void clear() {
        world = null;
        chunks = new LongHashMap();
        notifyCleared();
    }

    private void bind(World target) {
        if (target != world) {
            chunks = new LongHashMap();
            world = target;
            notifyCleared();
        }
    }

    private void notifyCleared() {
        for (Listener listener : listeners) listener.onAllChunksCleared();
    }

    private static boolean isClientWorld(World target) {
        return target != null && target.isRemote;
    }
}
