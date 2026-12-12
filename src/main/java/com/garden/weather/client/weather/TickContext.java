package com.garden.weather.client.weather;

import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.BiomeTraits;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;

/** What every subsystem needs for one tick. Created by {@link WeatherClient}. */
@SideOnly(Side.CLIENT)
public final class TickContext {

    private final WorldClient world;
    private final Entity view;
    private final long tick;
    private final WorldView worldView;
    private final BiomeTraits traits;

    TickContext(WorldClient world, Entity view, long tick, WorldView worldView, BiomeTraits traits) {
        this.world = world;
        this.view = view;
        this.tick = tick;
        this.worldView = worldView;
        this.traits = traits;
    }

    public WorldClient world() {
        return world;
    }

    /** Camera entity; never null while the context exists. */
    public Entity view() {
        return view;
    }

    /** Ticks since the client started, monotonic. */
    public long tick() {
        return tick;
    }

    /**
     * The camera stands in a desert biome: the desert emitter owns sand there.
     * Read lazily: the snapshot subsystem updates earlier in the same tick.
     */
    public boolean desertActive() {
        return traits.isDesert(worldView.biome((int) Math.floor(view.posX), (int) Math.floor(view.posZ)));
    }
}
