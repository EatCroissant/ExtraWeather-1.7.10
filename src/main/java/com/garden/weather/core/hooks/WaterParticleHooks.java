package com.garden.weather.core.hooks;

import net.minecraft.world.World;

/**
 * Common-side bridge used by the Entity ASM patch.
 *
 * Vanilla Entity.handleWaterMovement() creates its own bubble/splash crown
 * whenever an entity crosses the water state. ExtraWeather replaces that crown
 * with drop.png particles, so only those two calls are swallowed on the client.
 * Other World.spawnParticle calls and the server path remain untouched.
 */
public final class WaterParticleHooks {
    public static void spawnParticle(World world, String name,
            double x, double y, double z,
            double motionX, double motionY, double motionZ) {
        if (world == null) return;
        if (world.isRemote && ("splash".equals(name) || "bubble".equals(name))) {
            return;
        }
        world.spawnParticle(name, x, y, z, motionX, motionY, motionZ);
    }

    private WaterParticleHooks() {}
}
