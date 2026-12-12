package com.garden.weather.client.wind;

import com.garden.weather.wind.WindState;
import com.garden.weather.wind.WindStateReceiver;
import com.garden.weather.wind.WindStateSource;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.world.World;

import java.util.Random;

/**
 * The client's copy of the server wind. Written on the network thread,
 * read on the main thread: one immutable snapshot behind a volatile.
 *
 * Until the server sends a state (or on a server without the mod) a local
 * natural wind is used, so weather never stands still.
 */
@SideOnly(Side.CLIENT)
public final class ClientWindSync implements WindStateSource, WindStateReceiver {

    private final WindState local = WindState.natural(new Random().nextLong());
    private volatile Synced synced;

    @Override
    public void receive(int dimension, WindState state) {
        synced = new Synced(dimension, state);
    }

    @Override
    public WindState state(World world) {
        Synced current = synced;
        return current != null && current.dimension == world.provider.dimensionId ? current.state : local;
    }

    /** Whether the wind of {@code world} comes from the server. */
    public boolean isSynced(World world) {
        Synced current = synced;
        return current != null && current.dimension == world.provider.dimensionId;
    }

    /** Lives on the FML bus. A state of the previous server must not leak into the next. */
    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        synced = null;
    }

    private static final class Synced {
        final int dimension;
        final WindState state;

        Synced(int dimension, WindState state) {
            this.dimension = dimension;
            this.state = state;
        }
    }
}
