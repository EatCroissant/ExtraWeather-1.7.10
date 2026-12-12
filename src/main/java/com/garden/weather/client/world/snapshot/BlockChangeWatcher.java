package com.garden.weather.client.world.snapshot;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.World;

/**
 * Vanilla world listener that forwards block changes to the snapshot.
 * Everything else a world reports (sounds, particles, entities) is ignored.
 */
final class BlockChangeWatcher implements IWorldAccess {

    private final TerrainChangeListener listener;
    private World attached;

    BlockChangeWatcher(TerrainChangeListener listener) {
        this.listener = listener;
    }

    void attach(World world) {
        if (world == attached) return;
        detach();
        attached = world;
        if (world != null) world.addWorldAccess(this);
    }

    void detach() {
        if (attached != null) attached.removeWorldAccess(this);
        attached = null;
    }

    @Override
    public void markBlockForUpdate(int x, int y, int z) {
        listener.onColumnChanged(x, z);
    }

    @Override
    public void markBlockRangeForRenderUpdate(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        listener.onAreaChanged(minX, minZ, maxX, maxZ);
    }

    @Override
    public void markBlockForRenderUpdate(int x, int y, int z) {
        // Light-only change: terrain is the same.
    }

    @Override
    public void playSound(String sound, double x, double y, double z, float volume, float pitch) {
    }

    @Override
    public void playSoundToNearExcept(EntityPlayer player, String sound, double x, double y, double z,
            float volume, float pitch) {
    }

    @Override
    public void spawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) {
    }

    @Override
    public void onEntityCreate(Entity entity) {
    }

    @Override
    public void onEntityDestroy(Entity entity) {
    }

    @Override
    public void playRecord(String record, int x, int y, int z) {
    }

    @Override
    public void broadcastSound(int id, int x, int y, int z, int data) {
    }

    @Override
    public void playAuxSFX(EntityPlayer player, int id, int x, int y, int z, int data) {
    }

    @Override
    public void destroyBlockPartially(int breakerId, int x, int y, int z, int progress) {
    }

    @Override
    public void onStaticEntitiesChanged() {
    }
}
