package com.garden.weather.client.world;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

/**
 * Gate for every weather system: while the world is loading, weather does
 * not read blocks, biomes or heights at all.
 *
 * Ready means: a client world and view entity exist, the "Downloading
 * terrain" screen is closed, the chunk under the camera has arrived (see
 * {@link ChunkPresence}) and {@link #SETTLE_TICKS} ticks have passed since,
 * so the first second after joining is left to chunk meshing.
 */
@SideOnly(Side.CLIENT)
public final class WorldReadiness {

    private static final int SETTLE_TICKS = 20;

    private final ChunkPresence presence;
    private World world;
    private int readyTicks;

    public WorldReadiness(ChunkPresence presence) {
        this.presence = presence;
    }

    /** Advance once per client tick; returns the new state. */
    public boolean tick(Minecraft mc) {
        if (!isBasicallyReady(mc)) {
            readyTicks = 0;
            world = mc.theWorld;
            return false;
        }
        if (mc.theWorld != world) {
            world = mc.theWorld;
            readyTicks = 0;
        }
        if (readyTicks < SETTLE_TICKS) readyTicks++;
        return isReady();
    }

    /** State computed by the last {@link #tick}; cheap, safe from render events. */
    public boolean isReady() {
        return readyTicks >= SETTLE_TICKS;
    }

    public void reset() {
        world = null;
        readyTicks = 0;
    }

    private boolean isBasicallyReady(Minecraft mc) {
        if (mc.theWorld == null || mc.currentScreen instanceof GuiDownloadTerrain) return false;
        Entity view = mc.renderViewEntity;
        if (view == null) return false;
        return presence.hasColumn((int) Math.floor(view.posX), (int) Math.floor(view.posZ));
    }
}
