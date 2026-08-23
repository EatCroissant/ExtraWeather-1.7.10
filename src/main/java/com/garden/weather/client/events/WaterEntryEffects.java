package com.garden.weather.client.events;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import com.garden.weather.particle.water.RippleFX;
import com.garden.weather.particle.water.SplashFX;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Client-only water-entry VFX for ordinary entities and dropped items.
 *
 * A state cache detects the dry -> water transition, using the previous dry
 * vertical velocity so water drag cannot erase the impact strength before
 * the splash is built. Surface swimmers use a distance-based emission budget:
 * moving chickens/players keep throwing custom drop.png droplets without the
 * vanilla blue splash crown, while standing/bobbing entities stay quiet.
 */
@SideOnly(Side.CLIENT)
public final class WaterEntryEffects {
    private static final double EFFECT_RADIUS = 56.0;
    private static final double EFFECT_RADIUS_SQ = EFFECT_RADIUS * EFFECT_RADIUS;
    private static final double MIN_FALL_SPEED = 0.070;
    private static final double ITEM_MIN_FALL_SPEED = 0.028;
    private static final int REARM_DRY_TICKS = 6;
    private static final double SURFACE_CLEARANCE = 0.09;
    private static final Map<Entity, EntryState> STATES = new WeakHashMap<Entity, EntryState>();
    private static WorldClient lastWorld;

    public static void tick(WorldClient world, Entity view) {
        if (world == null || view == null) {
            reset();
            return;
        }
        if (lastWorld != world) {
            STATES.clear();
            lastWorld = world;
        }

        @SuppressWarnings("unchecked")
        List<Entity> entities = world.loadedEntityList;
        for (Entity entity : entities) {
            if (entity == null || entity.isDead || entity.boundingBox == null) continue;
            if (entity.getDistanceSqToEntity(view) > EFFECT_RADIUS_SQ) continue;

            AxisAlignedBB bb = entity.boundingBox;
            WaterContact contact = findWaterContact(world, bb);
            EntryState state = STATES.get(entity);
            if (state == null) {
                // An entity that is first observed already swimming must not create
                // an artificial shoreline splash. Dry entities start armed so their
                // first real downward crossing can still be detected.
                STATES.put(entity, new EntryState(contact != null, contact == null,
                        entity.posY, bb.minY, entity.motionY, contact));
                continue;
            }

            if (contact != null) {
                if (!state.wet && state.armed) {
                    double displacement = Math.max(0.0, state.prevY - entity.posY);
                    double bottomDisplacement = Math.max(0.0, state.prevMinY - bb.minY);
                    double fallSpeed = Math.max(Math.max(0.0, -state.prevMotionY),
                            Math.max(displacement, bottomDisplacement));
                    double threshold = entity instanceof EntityItem
                            ? ITEM_MIN_FALL_SPEED : MIN_FALL_SPEED;

                    // A real entry is a DOWNWARD crossing of the water surface.
                    // Mere contact while swimming out, walking along a bank, or
                    // bobbing at the edge must never fire the effect.
                    boolean descending = state.prevMotionY < -threshold * 0.65
                            || bottomDisplacement >= threshold * 0.55;
                    boolean crossedSurface = state.prevMinY >= contact.surfaceY - 0.025
                            && bb.minY <= contact.surfaceY + 0.055;

                    if (descending && crossedSurface && fallSpeed >= threshold) {
                        spawnImpact(world, entity, contact, fallSpeed);
                    }
                }

                state.wet = true;
                state.armed = false;
                state.dryTicks = 0;
                state.lastSurfaceY = contact.surfaceY;
                state.lastWaterX = contact.x + 0.5;
                state.lastWaterZ = contact.z + 0.5;

                if (!(entity instanceof EntityItem)) {
                    WaterContact exposedSurface = findExposedSurfaceContact(world, bb);
                    if (exposedSurface != null) {
                        spawnSurfaceSwim(world, entity, exposedSurface, state);
                    } else {
                        state.swimBudget = Math.min(state.swimBudget, 0.35);
                        state.rippleBudget = Math.min(state.rippleBudget, 0.20);
                    }
                }
            } else if (state.wet) {
                // Do not re-arm as soon as the feet momentarily leave the liquid.
                // When a player swims upward or crosses a shoreline the lower BB
                // can alternate water/dry for several ticks. Require a stable,
                // genuinely clear position before another impact is possible.
                state.dryTicks++;
                if (state.dryTicks >= REARM_DRY_TICKS
                        && isClearlyOutOfWater(entity, state)) {
                    state.wet = false;
                    state.armed = true;
                    state.dryTicks = 0;
                    state.swimBudget = 0.0;
                    state.rippleBudget = 0.0;
                }
            }

            state.prevY = entity.posY;
            state.prevMinY = bb.minY;
            state.prevMotionY = entity.motionY;
        }
    }

    public static void reset() {
        STATES.clear();
        lastWorld = null;
    }

    private static boolean isClearlyOutOfWater(Entity entity, EntryState state) {
        if (entity.boundingBox == null) return false;

        // Walking onto a bank normally puts the feet only a little above a source
        // block's visual surface, so a small vertical clearance is enough.
        if (!Double.isNaN(state.lastSurfaceY)
                && entity.boundingBox.minY > state.lastSurfaceY + SURFACE_CLEARANCE) {
            return true;
        }

        // Also allow re-arming after moving well away from the previous contact.
        // This handles flat shores whose block top is almost level with the water.
        double dx = entity.posX - state.lastWaterX;
        double dz = entity.posZ - state.lastWaterZ;
        return dx * dx + dz * dz > 1.35 * 1.35;
    }

    private static void spawnImpact(WorldClient world, Entity entity,
            WaterContact contact, double fallSpeed) {
        AxisAlignedBB bb = entity.boundingBox;
        double widthX = Math.max(0.12, bb.maxX - bb.minX);
        double widthZ = Math.max(0.12, bb.maxZ - bb.minZ);
        double footprint = Math.max(widthX, widthZ);
        double impact = clamp(fallSpeed, 0.0, 1.35);

        int drops;
        if (entity instanceof EntityItem) {
            drops = clampInt((int) Math.round(2.0 + impact * 8.0), 2, 7);
        } else {
            drops = clampInt((int) Math.round(3.0 + footprint * 2.5 + impact * 13.0), 3, 24);
        }

        double centerX = (bb.minX + bb.maxX) * 0.5;
        double centerZ = (bb.minZ + bb.maxZ) * 0.5;
        double radiusX = Math.max(0.10, widthX * 0.55);
        double radiusZ = Math.max(0.10, widthZ * 0.55);
        float impulse = (float) clamp(0.82 + impact * 1.55, 0.82, 2.25);
        float sizeMultiplier = (float) clamp(0.85 + footprint * 0.20 + impact * 0.18,
                0.85, 1.45);

        for (int i = 0; i < drops; i++) {
            double angle = (Math.PI * 2.0 * (i + world.rand.nextDouble())) / drops;
            double radial = 0.28 + world.rand.nextDouble() * 0.72;
            double outwardX = Math.cos(angle);
            double outwardZ = Math.sin(angle);
            double px = centerX + outwardX * radiusX * radial;
            double pz = centerZ + outwardZ * radiusZ * radial;
            double surfaceY = findWaterSurfaceNear(world, px, contact.surfaceY, pz);
            if (Double.isNaN(surfaceY)) {
                // Shoreline/partial-footprint hit: pull the particle back toward
                // the actual water contact instead of spawning it over dry land.
                px = (px + contact.x + 0.5) * 0.5;
                pz = (pz + contact.z + 0.5) * 0.5;
                surfaceY = findWaterSurfaceNear(world, px, contact.surfaceY, pz);
                if (Double.isNaN(surfaceY)) surfaceY = contact.surfaceY;
            }

            // The custom SplashFX constructor keeps the 4x4 drop sprite, but
            // gives entity impacts a stronger radial impulse and slight size scaling.
            ParticleManager.add(new SplashFX(world, px, surfaceY + 0.025, pz,
                    (float) (outwardX * (0.55 + impact * 1.35)),
                    (float) (outwardZ * (0.55 + impact * 1.35)),
                    impulse, sizeMultiplier));
        }

        // One readable surface ring for items/small mobs; larger bodies may
        // create a second offset ring so the effect surrounds the footprint.
        float rippleScale = (float) clamp(0.22 + footprint * 0.22 + impact * 0.18,
                0.22, 0.90);
        double centerSurface = findWaterSurfaceNear(world, centerX, contact.surfaceY, centerZ);
        if (Double.isNaN(centerSurface)) {
            centerX = contact.x + 0.5;
            centerZ = contact.z + 0.5;
            centerSurface = contact.surfaceY;
        }
        ParticleManager.add(new RippleFX(world, centerX, centerSurface + 0.012,
                centerZ, rippleScale));
        if (!(entity instanceof EntityItem) && footprint > 1.15 && impact > 0.16) {
            double angle = world.rand.nextDouble() * Math.PI * 2.0;
            double px = centerX + Math.cos(angle) * Math.min(0.8, radiusX * 0.55);
            double pz = centerZ + Math.sin(angle) * Math.min(0.8, radiusZ * 0.55);
            double surfaceY = findWaterSurfaceNear(world, px, contact.surfaceY, pz);
            if (!Double.isNaN(surfaceY)) {
                ParticleManager.add(new RippleFX(world, px,
                        surfaceY + 0.012, pz, rippleScale * 0.72f));
            }
        }
    }

    /**
     * Emit custom drop.png particles while a living entity actually travels along
     * the exposed water surface. The budget is proportional to distance travelled,
     * not to ticks, so slow chickens and faster players keep a stable visual density.
     */
    private static void spawnSurfaceSwim(WorldClient world, Entity entity,
            WaterContact surface, EntryState state) {
        if (entity.onGround || entity.boundingBox == null) {
            state.swimBudget = Math.min(state.swimBudget, 0.35);
            return;
        }

        double vx = entity.motionX;
        double vz = entity.motionZ;
        double speedSq = vx * vx + vz * vz;
        if (speedSq < 0.00016) { // ~0.013 blocks/tick: ignore stationary bobbing
            state.swimBudget = Math.min(state.swimBudget, 0.45);
            state.rippleBudget = Math.min(state.rippleBudget, 0.25);
            return;
        }

        AxisAlignedBB bb = entity.boundingBox;
        double height = Math.max(0.1, bb.maxY - bb.minY);
        double submerged = surface.surfaceY - bb.minY;
        // Must genuinely straddle the exposed surface. Deep swimmers have no
        // exposed water block intersecting their body and fail this test.
        if (submerged < -0.10 || submerged > height * 0.94) {
            return;
        }

        double speed = Math.sqrt(speedSq);
        double widthX = Math.max(0.18, bb.maxX - bb.minX);
        double widthZ = Math.max(0.18, bb.maxZ - bb.minZ);
        double footprint = Math.max(widthX, widthZ);

        // Distance-based emission. At normal player swim speed this is roughly
        // one small crown every 2-3 ticks; chickens accumulate it more slowly.
        state.swimBudget = Math.min(2.5, state.swimBudget
                + speed * (3.8 + footprint * 1.8));
        state.rippleBudget = Math.min(2.0, state.rippleBudget
                + speed * (1.4 + footprint * 0.6));

        double inv = 1.0 / Math.max(0.0001, speed);
        double dirX = vx * inv;
        double dirZ = vz * inv;
        double sideX = -dirZ;
        double sideZ = dirX;
        double centerX = (bb.minX + bb.maxX) * 0.5;
        double centerZ = (bb.minZ + bb.maxZ) * 0.5;

        while (state.swimBudget >= 1.0) {
            state.swimBudget -= 1.0;
            int drops = clampInt(1 + (speed > 0.065 ? 1 : 0)
                    + (footprint > 0.95 ? 1 : 0), 1, 3);
            for (int i = 0; i < drops; i++) {
                // Spawn beside/behind the moving body so the droplets surround
                // the wake instead of forming a dot at the entity centre.
                double side = (world.rand.nextDouble() * 2.0 - 1.0)
                        * Math.max(0.16, footprint * 0.48);
                double back = Math.max(0.05, footprint * (0.18 + world.rand.nextDouble() * 0.28));
                double px = centerX - dirX * back + sideX * side;
                double pz = centerZ - dirZ * back + sideZ * side;
                double sy = findWaterSurfaceNear(world, px, surface.surfaceY, pz);
                if (Double.isNaN(sy)) {
                    px = (px + surface.x + 0.5) * 0.5;
                    pz = (pz + surface.z + 0.5) * 0.5;
                    sy = findWaterSurfaceNear(world, px, surface.surfaceY, pz);
                }
                if (Double.isNaN(sy)) continue;

                float impulse = (float) clamp(0.58 + speed * 2.6, 0.58, 1.15);
                float size = (float) clamp(0.72 + footprint * 0.16, 0.72, 1.05);
                // Give a tiny backward bias: the entity moves out of the crown
                // while the droplets stay behind on the water surface.
                ParticleManager.add(new SplashFX(world, px, sy + 0.025, pz,
                        (float) (-vx * 0.55), (float) (-vz * 0.55), impulse, size));
            }
        }

        if (state.rippleBudget >= 1.0) {
            state.rippleBudget -= 1.0;
            double px = centerX - dirX * Math.max(0.06, footprint * 0.22);
            double pz = centerZ - dirZ * Math.max(0.06, footprint * 0.22);
            double sy = findWaterSurfaceNear(world, px, surface.surfaceY, pz);
            if (!Double.isNaN(sy)) {
                float scale = (float) clamp(0.17 + footprint * 0.13 + speed * 0.35,
                        0.17, 0.48);
                ParticleManager.add(new RippleFX(world, px, sy + 0.012, pz, scale));
            }
        }
    }

    /**
     * Find an EXPOSED water surface intersecting the entity body. Interior water
     * blocks are ignored, which prevents underwater entities from producing a wake.
     */
    private static WaterContact findExposedSurfaceContact(WorldClient world, AxisAlignedBB bb) {
        int minX = MathHelper.floor_double(bb.minX + 0.001);
        int maxX = MathHelper.floor_double(bb.maxX - 0.001);
        int minZ = MathHelper.floor_double(bb.minZ + 0.001);
        int maxZ = MathHelper.floor_double(bb.maxZ - 0.001);
        int minY = MathHelper.floor_double(bb.minY - 0.25);
        int maxY = MathHelper.floor_double(bb.maxY + 0.20);

        WaterContact best = null;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    if (!world.blockExists(x, y, z)) continue;
                    Block block = world.getBlock(x, y, z);
                    if (block == null || block.getMaterial() != Material.water) continue;
                    Block above = world.getBlock(x, y + 1, z);
                    if (above != null && above.getMaterial() == Material.water) continue;

                    double surfaceY = liquidSurfaceY(world, x, y, z);
                    if (surfaceY < bb.minY - 0.12 || surfaceY > bb.maxY + 0.12) continue;
                    if (best == null || surfaceY > best.surfaceY) {
                        best = new WaterContact(x, z, surfaceY);
                    }
                }
            }
        }
        return best;
    }

    /** Find the highest water surface intersecting the lower part of the entity. */
    private static WaterContact findWaterContact(WorldClient world, AxisAlignedBB bb) {
        int minX = MathHelper.floor_double(bb.minX + 0.001);
        int maxX = MathHelper.floor_double(bb.maxX - 0.001);
        int minZ = MathHelper.floor_double(bb.minZ + 0.001);
        int maxZ = MathHelper.floor_double(bb.maxZ - 0.001);
        int minY = MathHelper.floor_double(bb.minY - 0.20);
        int maxY = MathHelper.floor_double(bb.minY + Math.min(0.42, (bb.maxY - bb.minY) * 0.28));

        WaterContact best = null;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!world.blockExists(x, minY, z)) continue;
                for (int y = minY; y <= maxY; y++) {
                    Block block = world.getBlock(x, y, z);
                    if (block == null || block.getMaterial() != Material.water) continue;
                    double surfaceY = liquidSurfaceY(world, x, y, z);
                    if (bb.minY > surfaceY + 0.08 || bb.maxY < y) continue;
                    if (best == null || surfaceY > best.surfaceY) {
                        best = new WaterContact(x, z, surfaceY);
                    }
                }
            }
        }
        return best;
    }

    private static double findWaterSurfaceNear(WorldClient world, double x,
            double fallbackY, double z) {
        int bx = MathHelper.floor_double(x);
        int bz = MathHelper.floor_double(z);
        int baseY = MathHelper.floor_double(fallbackY);
        for (int y = baseY + 1; y >= baseY - 2; y--) {
            if (!world.blockExists(bx, y, bz)) continue;
            Block block = world.getBlock(bx, y, bz);
            if (block != null && block.getMaterial() == Material.water) {
                return liquidSurfaceY(world, bx, y, bz);
            }
        }
        return Double.NaN;
    }

    /** Vanilla 1.7.10 liquid surface formula without relying on obfuscated helpers. */
    private static double liquidSurfaceY(WorldClient world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (meta >= 8) meta = 0;
        return y + 1.0 - (meta + 1) / 9.0;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static final class EntryState {
        boolean wet;
        boolean armed;
        int dryTicks;
        double prevY;
        double prevMinY;
        double prevMotionY;
        double lastSurfaceY = Double.NaN;
        double lastWaterX;
        double lastWaterZ;
        double swimBudget;
        double rippleBudget;

        EntryState(boolean wet, boolean armed, double prevY, double prevMinY,
                double prevMotionY, WaterContact contact) {
            this.wet = wet;
            this.armed = armed;
            this.prevY = prevY;
            this.prevMinY = prevMinY;
            this.prevMotionY = prevMotionY;
            if (contact != null) {
                this.lastSurfaceY = contact.surfaceY;
                this.lastWaterX = contact.x + 0.5;
                this.lastWaterZ = contact.z + 0.5;
            }
        }
    }

    private static final class WaterContact {
        final int x;
        final int z;
        final double surfaceY;

        WaterContact(int x, int z, double surfaceY) {
            this.x = x;
            this.z = z;
            this.surfaceY = surfaceY;
        }
    }

    private WaterEntryEffects() {}
}
