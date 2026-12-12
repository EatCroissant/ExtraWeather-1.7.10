package com.garden.weather.client.weather.system;

import com.garden.weather.particle.system.ParticleSystem;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Awaits the particle step at the start of every client tick, before chunk
 * packets, block updates or input can change what the step reads. When the
 * game catches up several ticks in a row, no frame is rendered in between,
 * so the renderer alone would not be enough.
 */
@SideOnly(Side.CLIENT)
public final class ParticleTickBarrier {

    private final ParticleSystem particles;

    public ParticleTickBarrier(ParticleSystem particles) {
        this.particles = particles;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) particles.awaitStep();
    }
}
