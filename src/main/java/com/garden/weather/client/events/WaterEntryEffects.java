package com.garden.weather.client.events;

import com.garden.weather.client.world.ChunkPresence;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.water.RippleFX;
import com.garden.weather.particle.water.SplashFX;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Client-only water-entry VFX for ordinary entities and dropped items.
 *
 * A state cache detects the dry -> water transition, using the previous dry
 * vertical velocity so water drag cannot erase the impact strength before
 * the splash is built. Surface swimmers use a distance-based emission budget:
 * moving chickens/players keep throwing custom drop.png droplets without the
 * vanilla blue splash crown, while standing/bobbing entities stay quiet.
 *
 * Cost: one pass over {@code loadedEntityList} per tick on the main thread;
 * only entities inside {@link #EFFECT_RADIUS} probe blocks, and every probe
 * is guarded by {@link ChunkPresence} so no chunk is ever loaded.
 */
@SideOnly(Side.CLIENT)
public final class WaterEntryEffects {

    private static final double TWO_PI = Math.PI * 2.0;

    // --- Detection ---------------------------------------------------------
    private static final double EFFECT_RADIUS = 56.0;
    private static final double EFFECT_RADIUS_SQ = EFFECT_RADIUS * EFFECT_RADIUS;
    private static final double MIN_FALL_SPEED = 0.070;
    private static final double ITEM_MIN_FALL_SPEED = 0.028;
    private static final int REARM_DRY_TICKS = 6;
    private static final double SURFACE_CLEARANCE = 0.09;
    /** Moving this far from the last contact re-arms the entity on flat shores. */
    private static final double REARM_DISTANCE = 1.35;
    private static final double REARM_DISTANCE_SQ = REARM_DISTANCE * REARM_DISTANCE;
    /** Share of the threshold the previous motion must exceed to count as descending. */
    private static final double DESCENT_MOTION_SHARE = 0.65;
    /** Share of the threshold the box bottom must drop by to count as descending. */
    private static final double DESCENT_DISPLACEMENT_SHARE = 0.55;
    private static final double CROSS_ABOVE_TOLERANCE = 0.025;
    private static final double CROSS_BELOW_TOLERANCE = 0.055;

    // --- Block probing -----------------------------------------------------
    /** Shrinks the box so an edge lying exactly on a block border stays in one block. */
    private static final double EDGE_EPSILON = 0.001;
    private static final double EXPOSED_PROBE_BELOW = 0.25;
    private static final double EXPOSED_PROBE_ABOVE = 0.20;
    private static final double EXPOSED_SURFACE_MARGIN = 0.12;
    private static final double CONTACT_PROBE_BELOW = 0.20;
    private static final double CONTACT_PROBE_MAX = 0.42;
    private static final double CONTACT_PROBE_HEIGHT_SHARE = 0.28;
    private static final double CONTACT_SURFACE_MARGIN = 0.08;
    private static final int NEAR_SEARCH_ABOVE = 1;
    private static final int NEAR_SEARCH_BELOW = 2;
    /** Moving a missed sample halfway back to the contact block centre. */
    private static final double PULL_BACK_SHARE = 0.5;

    // --- Impact splash -----------------------------------------------------
    private static final double MIN_IMPACT_WIDTH = 0.12;
    private static final double MAX_IMPACT = 1.35;
    private static final double ITEM_DROPS_BASE = 2.0;
    private static final double ITEM_DROPS_PER_IMPACT = 8.0;
    private static final int ITEM_MIN_DROPS = 2;
    private static final int ITEM_MAX_DROPS = 7;
    private static final double BODY_DROPS_BASE = 3.0;
    private static final double BODY_DROPS_PER_FOOTPRINT = 2.5;
    private static final double BODY_DROPS_PER_IMPACT = 13.0;
    private static final int BODY_MIN_DROPS = 3;
    private static final int BODY_MAX_DROPS = 24;
    private static final double MIN_IMPACT_RADIUS = 0.10;
    private static final double IMPACT_RADIUS_SHARE = 0.55;
    private static final double IMPULSE_BASE = 0.82;
    private static final double IMPULSE_PER_IMPACT = 1.55;
    private static final double IMPULSE_MAX = 2.25;
    private static final double SIZE_BASE = 0.85;
    private static final double SIZE_PER_FOOTPRINT = 0.20;
    private static final double SIZE_PER_IMPACT = 0.18;
    private static final double SIZE_MAX = 1.45;
    private static final double RADIAL_MIN = 0.28;
    private static final double RADIAL_SPREAD = 0.72;
    private static final double OUTWARD_BASE = 0.55;
    private static final double OUTWARD_PER_IMPACT = 1.35;
    /** Drops start just above the surface so they never clip into the water quad. */
    private static final double SPLASH_LIFT = 0.025;
    private static final double RIPPLE_LIFT = 0.012;

    // --- Impact ripples ----------------------------------------------------
    private static final double RIPPLE_BASE = 0.22;
    private static final double RIPPLE_PER_FOOTPRINT = 0.22;
    private static final double RIPPLE_PER_IMPACT = 0.18;
    private static final double RIPPLE_MAX = 0.90;
    private static final double SECOND_RING_FOOTPRINT = 1.15;
    private static final double SECOND_RING_IMPACT = 0.16;
    private static final double SECOND_RING_MAX_OFFSET = 0.8;
    private static final double SECOND_RING_OFFSET_SHARE = 0.55;
    private static final float SECOND_RING_SCALE = 0.72f;

    // --- Surface swimming --------------------------------------------------
    /** Budget caps while the entity is not actually swimming on the surface. */
    private static final double SUBMERGED_SWIM_CAP = 0.35;
    private static final double SUBMERGED_RIPPLE_CAP = 0.20;
    private static final double BOBBING_SWIM_CAP = 0.45;
    private static final double BOBBING_RIPPLE_CAP = 0.25;
    /** About 0.013 blocks per tick: slower motion is stationary bobbing. */
    private static final double MIN_SWIM_SPEED_SQ = 0.00016;
    private static final double MIN_BODY_HEIGHT = 0.1;
    private static final double MIN_SUBMERGED = -0.10;
    private static final double MAX_SUBMERGED_SHARE = 0.94;
    private static final double MIN_SWIM_WIDTH = 0.18;
    private static final double SWIM_BUDGET_MAX = 2.5;
    private static final double SWIM_BUDGET_BASE = 3.8;
    private static final double SWIM_BUDGET_PER_FOOTPRINT = 1.8;
    private static final double RIPPLE_BUDGET_MAX = 2.0;
    private static final double RIPPLE_BUDGET_BASE = 1.4;
    private static final double RIPPLE_BUDGET_PER_FOOTPRINT = 0.6;
    /** One unit of budget pays for one crown or one ripple. */
    private static final double BUDGET_UNIT = 1.0;
    private static final double MIN_SPEED = 0.0001;
    private static final double FAST_SWIM_SPEED = 0.065;
    private static final double LARGE_FOOTPRINT = 0.95;
    private static final int MIN_WAKE_DROPS = 1;
    private static final int MAX_WAKE_DROPS = 3;
    private static final double WAKE_SIDE_MIN = 0.16;
    private static final double WAKE_SIDE_SHARE = 0.48;
    private static final double WAKE_BACK_MIN = 0.05;
    private static final double WAKE_BACK_BASE = 0.18;
    private static final double WAKE_BACK_SPREAD = 0.28;
    private static final double WAKE_IMPULSE_BASE = 0.58;
    private static final double WAKE_IMPULSE_PER_SPEED = 2.6;
    private static final double WAKE_IMPULSE_MAX = 1.15;
    private static final double WAKE_SIZE_BASE = 0.72;
    private static final double WAKE_SIZE_PER_FOOTPRINT = 0.16;
    private static final double WAKE_SIZE_MAX = 1.05;
    /** Backward bias: the entity leaves the crown behind on the water. */
    private static final double WAKE_DRAG = 0.55;
    private static final double WAKE_RIPPLE_BACK_MIN = 0.06;
    private static final double WAKE_RIPPLE_BACK_SHARE = 0.22;
    private static final double WAKE_RIPPLE_BASE = 0.17;
    private static final double WAKE_RIPPLE_PER_FOOTPRINT = 0.13;
    private static final double WAKE_RIPPLE_PER_SPEED = 0.35;
    private static final double WAKE_RIPPLE_MAX = 0.48;

    private final Map<Entity, EntryState> states = new WeakHashMap<Entity, EntryState>();
    private final ParticleEnvironment env;
    private final ChunkPresence presence;
    private WorldClient lastWorld;

    public WaterEntryEffects(ParticleEnvironment env, ChunkPresence presence) {
        this.env = env;
        this.presence = presence;
    }

    public void tick(WorldClient world, Entity view) {
        if (world == null || view == null) {
            reset();
            return;
        }
        if (lastWorld != world) {
            states.clear();
            lastWorld = world;
        }

        @SuppressWarnings("unchecked")
        List<Entity> entities = world.loadedEntityList;
        for (Entity entity : entities) {
            if (entity == null || entity.isDead || entity.boundingBox == null) continue;
            if (entity.getDistanceSqToEntity(view) > EFFECT_RADIUS_SQ) continue;
            track(world, entity);
        }
    }

    public void reset() {
        states.clear();
        lastWorld = null;
    }

    private void track(WorldClient world, Entity entity) {
        AxisAlignedBB bb = entity.boundingBox;
        WaterContact contact = findWaterContact(world, bb);
        EntryState state = states.get(entity);
        if (state == null) {
            // An entity first observed already swimming must not create an
            // artificial shoreline splash. Dry entities start armed so their
            // first real downward crossing can still be detected.
            states.put(entity, new EntryState(contact != null, contact == null,
                    entity.posY, bb.minY, entity.motionY, contact));
            return;
        }

        if (contact != null) {
            if (!state.wet && state.armed) {
                detectEntry(world, entity, state, contact);
            }
            state.wet = true;
            state.armed = false;
            state.dryTicks = 0;
            state.rememberContact(contact);

            if (!(entity instanceof EntityItem)) {
                WaterContact exposedSurface = findExposedSurfaceContact(world, bb);
                if (exposedSurface != null) {
                    spawnSurfaceSwim(world, entity, exposedSurface, state);
                } else {
                    state.capBudgets(SUBMERGED_SWIM_CAP, SUBMERGED_RIPPLE_CAP);
                }
            }
        } else if (state.wet) {
            // Do not re-arm as soon as the feet momentarily leave the liquid:
            // swimming upward or crossing a shoreline alternates water/dry for
            // several ticks. Require a stable, genuinely clear position.
            state.dryTicks++;
            if (state.dryTicks >= REARM_DRY_TICKS && isClearlyOutOfWater(entity, state)) {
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

    private void detectEntry(WorldClient world, Entity entity, EntryState state, WaterContact contact) {
        AxisAlignedBB bb = entity.boundingBox;
        double displacement = Math.max(0.0, state.prevY - entity.posY);
        double bottomDisplacement = Math.max(0.0, state.prevMinY - bb.minY);
        double fallSpeed = Math.max(Math.max(0.0, -state.prevMotionY),
                Math.max(displacement, bottomDisplacement));
        double threshold = entity instanceof EntityItem ? ITEM_MIN_FALL_SPEED : MIN_FALL_SPEED;

        // A real entry is a DOWNWARD crossing of the water surface. Mere
        // contact while swimming out, walking along a bank, or bobbing at the
        // edge must never fire the effect.
        boolean descending = state.prevMotionY < -threshold * DESCENT_MOTION_SHARE
                || bottomDisplacement >= threshold * DESCENT_DISPLACEMENT_SHARE;
        boolean crossedSurface = state.prevMinY >= contact.surfaceY - CROSS_ABOVE_TOLERANCE
                && bb.minY <= contact.surfaceY + CROSS_BELOW_TOLERANCE;

        if (descending && crossedSurface && fallSpeed >= threshold) {
            spawnImpact(world, entity, contact, fallSpeed);
        }
    }

    private boolean isClearlyOutOfWater(Entity entity, EntryState state) {
        if (entity.boundingBox == null) return false;

        // Walking onto a bank puts the feet only a little above a source
        // block's visual surface, so a small vertical clearance is enough.
        if (!Double.isNaN(state.lastSurfaceY)
                && entity.boundingBox.minY > state.lastSurfaceY + SURFACE_CLEARANCE) {
            return true;
        }

        // Also re-arm after moving well away from the previous contact: flat
        // shores have a block top almost level with the water.
        double dx = entity.posX - state.lastWaterX;
        double dz = entity.posZ - state.lastWaterZ;
        return dx * dx + dz * dz > REARM_DISTANCE_SQ;
    }

    private void spawnImpact(WorldClient world, Entity entity, WaterContact contact, double fallSpeed) {
        AxisAlignedBB bb = entity.boundingBox;
        double widthX = Math.max(MIN_IMPACT_WIDTH, bb.maxX - bb.minX);
        double widthZ = Math.max(MIN_IMPACT_WIDTH, bb.maxZ - bb.minZ);
        double footprint = Math.max(widthX, widthZ);
        double impact = clamp(fallSpeed, 0.0, MAX_IMPACT);

        int drops = entity instanceof EntityItem
                ? clamp((int) Math.round(ITEM_DROPS_BASE + impact * ITEM_DROPS_PER_IMPACT),
                        ITEM_MIN_DROPS, ITEM_MAX_DROPS)
                : clamp((int) Math.round(BODY_DROPS_BASE + footprint * BODY_DROPS_PER_FOOTPRINT
                        + impact * BODY_DROPS_PER_IMPACT), BODY_MIN_DROPS, BODY_MAX_DROPS);

        double centerX = (bb.minX + bb.maxX) * LiquidSurface.BLOCK_CENTER;
        double centerZ = (bb.minZ + bb.maxZ) * LiquidSurface.BLOCK_CENTER;
        double radiusX = Math.max(MIN_IMPACT_RADIUS, widthX * IMPACT_RADIUS_SHARE);
        double radiusZ = Math.max(MIN_IMPACT_RADIUS, widthZ * IMPACT_RADIUS_SHARE);
        float impulse = (float) clamp(IMPULSE_BASE + impact * IMPULSE_PER_IMPACT, IMPULSE_BASE, IMPULSE_MAX);
        float sizeMultiplier = (float) clamp(SIZE_BASE + footprint * SIZE_PER_FOOTPRINT
                + impact * SIZE_PER_IMPACT, SIZE_BASE, SIZE_MAX);
        double outwardSpeed = OUTWARD_BASE + impact * OUTWARD_PER_IMPACT;

        for (int i = 0; i < drops; i++) {
            double angle = (TWO_PI * (i + env.random().nextDouble())) / drops;
            double radial = RADIAL_MIN + env.random().nextDouble() * RADIAL_SPREAD;
            double outwardX = Math.cos(angle);
            double outwardZ = Math.sin(angle);
            double px = centerX + outwardX * radiusX * radial;
            double pz = centerZ + outwardZ * radiusZ * radial;
            double surfaceY = findWaterSurfaceNear(world, px, contact.surfaceY, pz);
            if (Double.isNaN(surfaceY)) {
                // Shoreline/partial-footprint hit: pull the particle back toward
                // the actual water contact instead of spawning it over dry land.
                px = pullBack(px, contact.x);
                pz = pullBack(pz, contact.z);
                surfaceY = findWaterSurfaceNear(world, px, contact.surfaceY, pz);
                if (Double.isNaN(surfaceY)) surfaceY = contact.surfaceY;
            }
            env.sink().add(new SplashFX(env, px, surfaceY + SPLASH_LIFT, pz,
                    (float) (outwardX * outwardSpeed), (float) (outwardZ * outwardSpeed),
                    impulse, sizeMultiplier));
        }

        // One readable surface ring for items/small mobs; larger bodies get a
        // second offset ring so the effect surrounds the footprint.
        float rippleScale = (float) clamp(RIPPLE_BASE + footprint * RIPPLE_PER_FOOTPRINT
                + impact * RIPPLE_PER_IMPACT, RIPPLE_BASE, RIPPLE_MAX);
        double centerSurface = findWaterSurfaceNear(world, centerX, contact.surfaceY, centerZ);
        if (Double.isNaN(centerSurface)) {
            centerX = contact.x + LiquidSurface.BLOCK_CENTER;
            centerZ = contact.z + LiquidSurface.BLOCK_CENTER;
            centerSurface = contact.surfaceY;
        }
        env.sink().add(new RippleFX(env, centerX, centerSurface + RIPPLE_LIFT, centerZ, rippleScale));
        if (!(entity instanceof EntityItem) && footprint > SECOND_RING_FOOTPRINT
                && impact > SECOND_RING_IMPACT) {
            double angle = env.random().nextDouble() * TWO_PI;
            double px = centerX + Math.cos(angle)
                    * Math.min(SECOND_RING_MAX_OFFSET, radiusX * SECOND_RING_OFFSET_SHARE);
            double pz = centerZ + Math.sin(angle)
                    * Math.min(SECOND_RING_MAX_OFFSET, radiusZ * SECOND_RING_OFFSET_SHARE);
            double surfaceY = findWaterSurfaceNear(world, px, contact.surfaceY, pz);
            if (!Double.isNaN(surfaceY)) {
                env.sink().add(new RippleFX(env, px, surfaceY + RIPPLE_LIFT, pz,
                        rippleScale * SECOND_RING_SCALE));
            }
        }
    }

    /**
     * Emit drop.png particles while a living entity actually travels along the
     * exposed water surface. The budget is proportional to distance travelled,
     * not to ticks, so slow chickens and faster players keep a stable density.
     */
    private void spawnSurfaceSwim(WorldClient world, Entity entity, WaterContact surface, EntryState state) {
        if (entity.onGround || entity.boundingBox == null) {
            state.capBudgets(SUBMERGED_SWIM_CAP, state.rippleBudget);
            return;
        }

        double vx = entity.motionX;
        double vz = entity.motionZ;
        double speedSq = vx * vx + vz * vz;
        if (speedSq < MIN_SWIM_SPEED_SQ) {
            state.capBudgets(BOBBING_SWIM_CAP, BOBBING_RIPPLE_CAP);
            return;
        }

        AxisAlignedBB bb = entity.boundingBox;
        double height = Math.max(MIN_BODY_HEIGHT, bb.maxY - bb.minY);
        double submerged = surface.surfaceY - bb.minY;
        // Must genuinely straddle the exposed surface. Deep swimmers have no
        // exposed water block intersecting their body and fail this test.
        if (submerged < MIN_SUBMERGED || submerged > height * MAX_SUBMERGED_SHARE) {
            return;
        }

        double speed = Math.sqrt(speedSq);
        double footprint = Math.max(Math.max(MIN_SWIM_WIDTH, bb.maxX - bb.minX),
                Math.max(MIN_SWIM_WIDTH, bb.maxZ - bb.minZ));

        // Distance-based emission. At normal player swim speed this is roughly
        // one small crown every 2-3 ticks; chickens accumulate it more slowly.
        state.swimBudget = Math.min(SWIM_BUDGET_MAX, state.swimBudget
                + speed * (SWIM_BUDGET_BASE + footprint * SWIM_BUDGET_PER_FOOTPRINT));
        state.rippleBudget = Math.min(RIPPLE_BUDGET_MAX, state.rippleBudget
                + speed * (RIPPLE_BUDGET_BASE + footprint * RIPPLE_BUDGET_PER_FOOTPRINT));

        double inv = 1.0 / Math.max(MIN_SPEED, speed);
        double dirX = vx * inv;
        double dirZ = vz * inv;
        double centerX = (bb.minX + bb.maxX) * LiquidSurface.BLOCK_CENTER;
        double centerZ = (bb.minZ + bb.maxZ) * LiquidSurface.BLOCK_CENTER;

        while (state.swimBudget >= BUDGET_UNIT) {
            state.swimBudget -= BUDGET_UNIT;
            spawnWakeCrown(world, surface, speed, footprint, centerX, centerZ, dirX, dirZ, vx, vz);
        }

        if (state.rippleBudget >= BUDGET_UNIT) {
            state.rippleBudget -= BUDGET_UNIT;
            double back = Math.max(WAKE_RIPPLE_BACK_MIN, footprint * WAKE_RIPPLE_BACK_SHARE);
            double px = centerX - dirX * back;
            double pz = centerZ - dirZ * back;
            double sy = findWaterSurfaceNear(world, px, surface.surfaceY, pz);
            if (!Double.isNaN(sy)) {
                float scale = (float) clamp(WAKE_RIPPLE_BASE + footprint * WAKE_RIPPLE_PER_FOOTPRINT
                        + speed * WAKE_RIPPLE_PER_SPEED, WAKE_RIPPLE_BASE, WAKE_RIPPLE_MAX);
                env.sink().add(new RippleFX(env, px, sy + RIPPLE_LIFT, pz, scale));
            }
        }
    }

    private void spawnWakeCrown(WorldClient world, WaterContact surface, double speed, double footprint,
            double centerX, double centerZ, double dirX, double dirZ, double vx, double vz) {
        // The side axis is the travel direction rotated by 90 degrees.
        double sideX = -dirZ;
        double sideZ = dirX;
        int drops = clamp(MIN_WAKE_DROPS + (speed > FAST_SWIM_SPEED ? 1 : 0)
                + (footprint > LARGE_FOOTPRINT ? 1 : 0), MIN_WAKE_DROPS, MAX_WAKE_DROPS);
        float impulse = (float) clamp(WAKE_IMPULSE_BASE + speed * WAKE_IMPULSE_PER_SPEED,
                WAKE_IMPULSE_BASE, WAKE_IMPULSE_MAX);
        float size = (float) clamp(WAKE_SIZE_BASE + footprint * WAKE_SIZE_PER_FOOTPRINT,
                WAKE_SIZE_BASE, WAKE_SIZE_MAX);
        for (int i = 0; i < drops; i++) {
            // Spawn beside/behind the moving body so the droplets surround
            // the wake instead of forming a dot at the entity centre.
            double side = (env.random().nextDouble() * 2.0 - 1.0)
                    * Math.max(WAKE_SIDE_MIN, footprint * WAKE_SIDE_SHARE);
            double back = Math.max(WAKE_BACK_MIN,
                    footprint * (WAKE_BACK_BASE + env.random().nextDouble() * WAKE_BACK_SPREAD));
            double px = centerX - dirX * back + sideX * side;
            double pz = centerZ - dirZ * back + sideZ * side;
            double sy = findWaterSurfaceNear(world, px, surface.surfaceY, pz);
            if (Double.isNaN(sy)) {
                px = pullBack(px, surface.x);
                pz = pullBack(pz, surface.z);
                sy = findWaterSurfaceNear(world, px, surface.surfaceY, pz);
            }
            if (Double.isNaN(sy)) continue;
            env.sink().add(new SplashFX(env, px, sy + SPLASH_LIFT, pz,
                    (float) (-vx * WAKE_DRAG), (float) (-vz * WAKE_DRAG), impulse, size));
        }
    }

    /**
     * Find an EXPOSED water surface intersecting the entity body. Interior water
     * blocks are ignored, which prevents underwater entities from producing a wake.
     */
    private WaterContact findExposedSurfaceContact(WorldClient world, AxisAlignedBB bb) {
        int minX = MathHelper.floor_double(bb.minX + EDGE_EPSILON);
        int maxX = MathHelper.floor_double(bb.maxX - EDGE_EPSILON);
        int minZ = MathHelper.floor_double(bb.minZ + EDGE_EPSILON);
        int maxZ = MathHelper.floor_double(bb.maxZ - EDGE_EPSILON);
        int minY = MathHelper.floor_double(bb.minY - EXPOSED_PROBE_BELOW);
        int maxY = MathHelper.floor_double(bb.maxY + EXPOSED_PROBE_ABOVE);

        WaterContact best = null;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    if (!presence.hasBlock(x, y, z) || !isWater(world, x, y, z)) continue;
                    if (isWater(world, x, y + 1, z)) continue;

                    double surfaceY = liquidSurfaceY(world, x, y, z);
                    if (surfaceY < bb.minY - EXPOSED_SURFACE_MARGIN
                            || surfaceY > bb.maxY + EXPOSED_SURFACE_MARGIN) continue;
                    if (best == null || surfaceY > best.surfaceY) {
                        best = new WaterContact(x, z, surfaceY);
                    }
                }
            }
        }
        return best;
    }

    /** Find the highest water surface intersecting the lower part of the entity. */
    private WaterContact findWaterContact(WorldClient world, AxisAlignedBB bb) {
        int minX = MathHelper.floor_double(bb.minX + EDGE_EPSILON);
        int maxX = MathHelper.floor_double(bb.maxX - EDGE_EPSILON);
        int minZ = MathHelper.floor_double(bb.minZ + EDGE_EPSILON);
        int maxZ = MathHelper.floor_double(bb.maxZ - EDGE_EPSILON);
        int minY = MathHelper.floor_double(bb.minY - CONTACT_PROBE_BELOW);
        int maxY = MathHelper.floor_double(bb.minY
                + Math.min(CONTACT_PROBE_MAX, (bb.maxY - bb.minY) * CONTACT_PROBE_HEIGHT_SHARE));

        WaterContact best = null;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!presence.hasBlock(x, minY, z)) continue;
                for (int y = minY; y <= maxY; y++) {
                    if (!isWater(world, x, y, z)) continue;
                    double surfaceY = liquidSurfaceY(world, x, y, z);
                    if (bb.minY > surfaceY + CONTACT_SURFACE_MARGIN || bb.maxY < y) continue;
                    if (best == null || surfaceY > best.surfaceY) {
                        best = new WaterContact(x, z, surfaceY);
                    }
                }
            }
        }
        return best;
    }

    private double findWaterSurfaceNear(WorldClient world, double x, double fallbackY, double z) {
        int bx = MathHelper.floor_double(x);
        int bz = MathHelper.floor_double(z);
        int baseY = MathHelper.floor_double(fallbackY);
        for (int y = baseY + NEAR_SEARCH_ABOVE; y >= baseY - NEAR_SEARCH_BELOW; y--) {
            if (presence.hasBlock(bx, y, bz) && isWater(world, bx, y, bz)) {
                return liquidSurfaceY(world, bx, y, bz);
            }
        }
        return Double.NaN;
    }

    private static boolean isWater(WorldClient world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        return block != null && block.getMaterial() == Material.water;
    }

    private static double liquidSurfaceY(WorldClient world, int x, int y, int z) {
        return LiquidSurface.surfaceY(y, world.getBlockMetadata(x, y, z));
    }

    private static double pullBack(double coordinate, int contactBlock) {
        return coordinate + (contactBlock + LiquidSurface.BLOCK_CENTER - coordinate) * PULL_BACK_SHARE;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int clamp(int value, int min, int max) {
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

        EntryState(boolean wet, boolean armed, double prevY, double prevMinY, double prevMotionY,
                WaterContact contact) {
            this.wet = wet;
            this.armed = armed;
            this.prevY = prevY;
            this.prevMinY = prevMinY;
            this.prevMotionY = prevMotionY;
            if (contact != null) rememberContact(contact);
        }

        void rememberContact(WaterContact contact) {
            lastSurfaceY = contact.surfaceY;
            lastWaterX = contact.x + LiquidSurface.BLOCK_CENTER;
            lastWaterZ = contact.z + LiquidSurface.BLOCK_CENTER;
        }

        void capBudgets(double swimCap, double rippleCap) {
            swimBudget = Math.min(swimBudget, swimCap);
            rippleBudget = Math.min(rippleBudget, rippleCap);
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
}
