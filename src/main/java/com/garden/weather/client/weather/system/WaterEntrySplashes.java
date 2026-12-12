package com.garden.weather.client.weather.system;

import com.garden.weather.client.events.WaterEntryEffects;
import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.world.ChunkPresence;
import com.garden.weather.particle.ParticleEnvironment;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Splashes when entities enter or leave water. */
@SideOnly(Side.CLIENT)
public final class WaterEntrySplashes implements WeatherSubsystem {

    private final WaterEntryEffects effects;

    public WaterEntrySplashes(ParticleEnvironment env, ChunkPresence presence) {
        this.effects = new WaterEntryEffects(env, presence);
    }

    @Override
    public String name() {
        return "waterEntry";
    }

    @Override
    public void tick(TickContext ctx) {
        effects.tick(ctx.world(), ctx.view());
    }

    @Override
    public void reset() {
        effects.reset();
    }
}
