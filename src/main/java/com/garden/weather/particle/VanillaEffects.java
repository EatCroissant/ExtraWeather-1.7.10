package com.garden.weather.particle;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.world.World;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Vanilla particles requested by weather particles. The vanilla effect
 * renderer is main-thread only, so requests made during a worker step are
 * queued and released on the main thread after the step.
 */
@SideOnly(Side.CLIENT)
public final class VanillaEffects {

    private static final double NO_VELOCITY = 0.0;

    private final ConcurrentLinkedQueue<Request> queue = new ConcurrentLinkedQueue<Request>();

    /** Any thread. */
    public void spawn(String name, double x, double y, double z) {
        queue.add(new Request(name, x, y, z));
    }

    /** Main thread. */
    public void flush(World world) {
        for (Request request = queue.poll(); request != null; request = queue.poll()) {
            if (world != null) {
                world.spawnParticle(request.name, request.x, request.y, request.z, NO_VELOCITY, NO_VELOCITY, NO_VELOCITY);
            }
        }
    }

    private static final class Request {

        final String name;
        final double x;
        final double y;
        final double z;

        Request(String name, double x, double y, double z) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
