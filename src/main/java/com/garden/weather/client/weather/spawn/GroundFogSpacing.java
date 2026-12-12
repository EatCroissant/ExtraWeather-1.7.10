package com.garden.weather.client.weather.spawn;

import com.garden.weather.particle.Particle;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Keeps ground fog layers apart. The global fog cap alone let every sample
 * over the only pond at fog height stack another layer in the same spot:
 * a few translucent layers on top of each other made an opaque sheet.
 *
 * Holds the live layers this emitter spawned (at most the fog density, a few
 * dozen), so the distance check is a short linear scan. Main thread only,
 * while the particle worker is idle.
 */
@SideOnly(Side.CLIENT)
final class GroundFogSpacing {

    /**
     * Centres closer than this share of the quad's half-width are rejected:
     * neighbouring layers may overlap at their faded edges, not stack.
     */
    private static final double MIN_GAP_SHARE = 1.5;

    private final List<Particle> layers = new ArrayList<Particle>();

    /** Whether a layer of half-width {@code size} centred here would not stack on another. */
    boolean isFree(double x, double z, double size) {
        double gap = size * MIN_GAP_SHARE;
        double gapSq = gap * gap;
        Iterator<Particle> it = layers.iterator();
        while (it.hasNext()) {
            Particle layer = it.next();
            if (layer.isDead()) {
                it.remove();
                continue;
            }
            double dx = layer.x() - x;
            double dz = layer.z() - z;
            if (dx * dx + dz * dz < gapSq) return false;
        }
        return true;
    }

    void track(Particle layer) {
        layers.add(layer);
    }
}
