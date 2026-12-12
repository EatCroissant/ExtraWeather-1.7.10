package com.garden.weather.particle;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Where emitters and particles put new particles, and their budget. */
@SideOnly(Side.CLIENT)
public interface ParticleSink {

    /** Accepts the particle; dead particles are dropped. Safe to call from {@link Particle#update()}. */
    void add(Particle particle);

    /** All live particles. */
    int size();

    /** Live particles of the kind. */
    int count(ParticleKind kind);

    /** The kind is below {@code maxParticleAmount}. */
    boolean canSpawn(ParticleKind kind);
}
