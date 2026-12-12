package com.garden.weather.client.weather.glass;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.wind.WindField;
import com.garden.weather.client.wind.WindVector;
import com.garden.weather.client.world.ChunkGeometry;
import com.garden.weather.client.world.ChunkPresence;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.BiomeTraits;
import com.garden.weather.client.world.climate.ClimateBlend;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.render.AtlasFrames;

import net.minecraft.block.Block;
import net.minecraft.block.BlockPane;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Client-side weather on nearby glass, on the same thread as the renderer.
 * With wet blocks on, rain-exposed sides of opaque blocks close to the camera
 * carry sparse drops too, and overhangs drip from their bottom edges.
 */
public final class GlassWeather implements WeatherSubsystem {
    private static final int RADIUS = 14;
    private static final int HEIGHT = 9;
    private static final int WIDTH = RADIUS * 2 + 1;
    private static final int SCAN_VOLUME = WIDTH * WIDTH * (HEIGHT * 2 + 1);
    private static final int SCAN_BUDGET = 1024;
    private static final int MAX_DROPS = 4200;
    private static final int MAX_BEADS_PER_FACE = 24;
    private static final int MAX_EDGE_DROPS = 192;
    private static final int EDGE_SEGMENTS = 8;
    private static final float BASE_SIDE_RAIN_CHANCE = 0.105f;
    private static final int CLIMATE_INTERVAL = 8;
    private static final ForgeDirection[] NEIGHBORS = ForgeDirection.VALID_DIRECTIONS;
    private static final PrecipitationType[] CLIMATES = PrecipitationType.values();
    private static final float RIM_CLEARANCE = 0.012f;
    private static final int MAX_IMPACTS = 384;
    private static final int MAX_FLAKES = 1000;
    private static final float SAND_BUILD_RATE = 0.016f;
    private static final float SAND_CLEAR_RATE = 0.007f;

    // --- Wet blocks ---------------------------------------------------------
    /** Opaque blocks get wet only this close to the camera: they are many. */
    private static final int WET_RADIUS = 10;
    private static final int MAX_SOLID_SURFACES = 2048;
    private static final int MAX_WET_BEADS = 6;
    /** Drop rate on a block side, as a share of the rate on glass. */
    private static final float WET_WALL_SHARE = 0.15f;
    /** Overhangs collect the water of their top: they drip much more. */
    private static final float WET_OVERHANG_SHARE = 0.5f;
    /** Overhang drops start in the lower part of the face, close to the drip edge. */
    private static final float OVERHANG_START_HIGH = 0.45f;
    private static final int DROP_WAIT_MIN = 20;
    private static final int DROP_WAIT_SPREAD = 125;

    // --- Frost --------------------------------------------------------------
    /** Frost level of a cold window while nothing falls: a fainter pattern. */
    private static final float FROST_CALM = 0.45f;
    private static final float FROST_GROWTH = 0.003f;
    private static final float FROST_GROWTH_PER_RAIN = 0.013f;
    /** Frost above its level in the cold recedes slowly; out of the cold it melts. */
    private static final float FROST_RECEDE = 0.002f;
    private static final float FROST_MELT = 0.016f;
    /** A face that gets or loses its roof changes over four seconds, not at once. */
    private static final float EXPOSURE_EASE = 1f / 80f;
    /** Rim edges appear and disappear over three seconds when windows join or split. */
    private static final float RIM_EASE = 1f / 60f;
    /** Snow sticking chance per tick: on top faces, and a gain over the rain side chance. */
    private static final float FLAKE_TOP_CHANCE = 0.14f;
    private static final float FLAKE_SIDE_GAIN = 2.5f;
    /** Rain side chance: base plus the windward share, capped. */
    private static final float SIDE_CHANCE_BASE = 0.025f;
    private static final float SIDE_CHANCE_WIND_GAIN = 0.08f;
    private static final float SIDE_CHANCE_WIND_MAX = 0.06f;

    /** Water soaks into rough stone: a bead creeps down at this share of its speed on glass. */
    private static final float WET_SLIDE_SHARE = 0.3f;

    // --- Snow on the roof of the glass --------------------------------------
    /** Snow piles up on a glass top over minutes of snowfall, not seconds. */
    private static final float ROOF_SNOW_GROWTH = 0.0003f;
    private static final float ROOF_SNOW_MELT = 0.004f;
    /** Roof snow on glass found during a snowfall: half the full layer. */
    private static final float ROOF_SNOW_SETTLED = 0.5f;

    // --- Climate borders ----------------------------------------------------
    /** Samples on each ring around a window when weighing its climate against the neighbourhood. */
    private static final int BLEND_RING_SAMPLES = 8;
    private static final double[] BLEND_RINGS = { ClimateBlend.RADIUS, ClimateBlend.RADIUS * 0.5 };
    private static final int[][] BLEND_OFFSETS = blendOffsets();

    // --- Discovery ----------------------------------------------------------
    /**
     * Glass found this close to the camera after a full scan around it was just
     * placed: it freezes over time. Anything else was there all along and is
     * shown in its settled state.
     */
    private static final int PLACED_RADIUS = 6;
    /** The camera moving this far from the last full scan makes every find "old" again. */
    private static final int PASS_DRIFT = 4;

    /** Mouth-to-glass distance at which the breath still reaches the pane, blocks. */
    private static final float BREATH_REACH = 2.0f;
    /** Up to this distance the breath fogs the pane fully, then fades to {@link #BREATH_FAR_STRENGTH}. */
    private static final float BREATH_FULL_REACH = 0.6f;
    private static final float BREATH_FAR_STRENGTH = 0.3f;
    /** Blocks searched around the mouth for a pane, in each direction. */
    private static final int BREATH_SEARCH = MathHelper.ceiling_float_int(BREATH_REACH);
    /** One exhale every 4-5.5 s, like a calm breathing rhythm. */
    private static final int BREATH_INTERVAL = 80;
    private static final int BREATH_INTERVAL_JITTER = 30;
    private static final int MAX_BREATHS = 3;
    /** Ticks before looking for a pane again when none was near. */
    private static final int BREATH_RETRY = 10;
    /** The mouth sits this far below the eye. */
    private static final double MOUTH_DROP = 0.15;
    /** Random spread of the patch centre around the point facing the mouth. */
    private static final float BREATH_SPREAD = 0.06f;
    private static final int[] RIM_EDGES = GlassSurface.RIM_EDGES;

    private final ChunkPresence chunks;
    private final WorldView climateView;
    private final BiomeTraits traits;
    private final WeatherSettings settings;
    private final WindField wind;
    private final WindVector airflow = new WindVector();
    private final Random random = new Random();
    private final Map<Long, GlassSurface> glass = new HashMap<>();
    private final List<GlassSurface> connectedGlass = new ArrayList<>();
    private final int[] climateVotes = new int[CLIMATES.length];
    final List<Drop> drops = new ArrayList<>();
    final List<EdgeDrop> edgeDrops = new ArrayList<>();
    final List<Impact> impacts = new ArrayList<>();
    final List<Flake> flakes = new ArrayList<>();
    final List<Breath> breaths = new ArrayList<>();

    private WorldClient world;
    private int scanIndex, centerX, centerY, centerZ;
    private boolean hasPatterns;
    private long nextClimateTick;
    private long climateEpoch;
    private long nextBreathTick;
    private float rain;
    private int solidSurfaces;
    /** A full scan pass finished around {@link #passX}/{@link #passZ}. */
    private boolean scannedAround;
    private int passX, passZ;

    public GlassWeather(ChunkPresence chunks, WorldView climateView, BiomeTraits traits,
            WeatherSettings settings, WindField wind) {
        this.chunks = chunks;
        this.climateView = climateView;
        this.traits = traits;
        this.settings = settings;
        this.wind = wind;
    }

    @Override
    public String name() {
        return "glass";
    }

    @Override
    public void tick(TickContext ctx) {
        if (ctx.world() != world) {
            reset();
            world = ctx.world();
        }
        if (world.provider.hasNoSky) return;
        Entity camera = ctx.view();
        centerX = MathHelper.floor_double(camera.posX);
        centerY = MathHelper.floor_double(camera.posY);
        centerZ = MathHelper.floor_double(camera.posZ);
        if (Math.abs(centerX - passX) > PASS_DRIFT || Math.abs(centerZ - passZ) > PASS_DRIFT) scannedAround = false;
        rain = settings.alwaysRaining() ? 1f : world.getRainStrength(1f);
        scan();
        dropOldSurfaces();
        if (ctx.tick() >= nextClimateTick) {
            updateClimate();
            nextClimateTick = ctx.tick() + CLIMATE_INTERVAL;
        }
        edgeDrops.removeIf(drop -> {
            if (advance(drop)) return false;
            drop.releaseRim();
            return true;
        });
        drops.removeIf(drop -> {
            if (advance(drop)) return false;
            drop.face.beads--;
            return true;
        });
        impacts.removeIf(impact -> !advance(impact));
        flakes.removeIf(flake -> {
            if (!contains(flake.glass, flake.face)) return true;
            // Out of the snow or under a new roof the flakes melt away instead of vanishing.
            if ((flake.glass.climate != PrecipitationType.SNOW || !flake.face.exposed)
                    && flake.age < flake.life - Flake.FADE_TICKS) {
                flake.age = flake.life - Flake.FADE_TICKS;
            }
            return ++flake.age >= flake.life;
        });
        breaths.removeIf(breath -> !breath.face.inside || !contains(breath.glass, breath.face)
                || ++breath.age >= breath.life);
        if (ctx.tick() >= nextBreathTick && breaths.size() < MAX_BREATHS && camera instanceof EntityLivingBase) {
            nextBreathTick = ctx.tick() + (breathe((EntityLivingBase) camera)
                    ? BREATH_INTERVAL + random.nextInt(BREATH_INTERVAL_JITTER) : BREATH_RETRY);
        }

        float rainDensity = rain * settings.rain().glassDensity() / 100f;
        wind.sample(camera.posX, camera.posZ, 1f, airflow);
        hasPatterns = false;
        int solids = 0;
        for (GlassSurface surface : glass.values()) {
            if (surface.solid) {
                solids++;
                wet(surface, rainDensity);
            } else {
                hasPatterns |= updateWeather(surface, rainDensity);
            }
        }
        solidSurfaces = solids;
    }

    @Override
    public void reset() {
        world = null;
        scanIndex = 0;
        nextClimateTick = 0;
        nextBreathTick = 0;
        hasPatterns = false;
        scannedAround = false;
        solidSurfaces = 0;
        glass.clear();
        drops.clear();
        edgeDrops.clear();
        impacts.clear();
        flakes.clear();
        breaths.clear();
    }

    Collection<GlassSurface> surfaces(WorldClient activeWorld) {
        return activeWorld == world && (hasPatterns || !drops.isEmpty() || !edgeDrops.isEmpty()
                || !impacts.isEmpty() || !flakes.isEmpty() || !breaths.isEmpty())
                ? glass.values() : Collections.emptyList();
    }

    private void scan() {
        for (int i = 0; i < SCAN_BUDGET; i++) {
            int index = scanIndex;
            scanIndex = (scanIndex + 1) % SCAN_VOLUME;
            if (scanIndex == 0) {
                scannedAround = true;
                passX = centerX;
                passZ = centerZ;
            }
            int dx = index % WIDTH - RADIUS;
            int dz = index / WIDTH % WIDTH - RADIUS;
            if (dx * dx + dz * dz > RADIUS * RADIUS) continue;
            int x = centerX + dx;
            int y = centerY + index / (WIDTH * WIDTH) - HEIGHT;
            int z = centerZ + dz;
            if (!chunks.hasBlock(x, y, z)) continue;
            Block block = world.getBlock(x, y, z);
            if (GlassSurface.supports(block)) {
                refresh(x, y, z, block);
            } else if (wettable(block, x, y, z, dx, dz)) {
                refreshSolid(x, y, z, block);
            } else {
                glass.remove(key(x, y, z));
            }
        }
    }

    private void dropOldSurfaces() {
        Iterator<GlassSurface> iterator = glass.values().iterator();
        while (iterator.hasNext()) {
            GlassSurface surface = iterator.next();
            int dx = surface.x - centerX;
            int dz = surface.z - centerZ;
            int radius = surface.solid ? WET_RADIUS : RADIUS;
            if (dx * dx + dz * dz > radius * radius || Math.abs(surface.y - centerY) > HEIGHT
                    || !chunks.hasBlock(surface.x, surface.y, surface.z)) {
                iterator.remove();
            }
        }
    }

    private void refresh(int x, int y, int z, Block block) {
        int shape = GlassSurface.shape(world, x, y, z, block);
        long key = key(x, y, z);
        GlassSurface surface = glass.get(key);
        if (surface == null || surface.solid || surface.block != block || surface.shape != shape) {
            surface = new GlassSurface(x, y, z, block, shape, false);
            surface.settleOnClimate = !placedNearby(x, z);
            glass.put(key, surface);
        }
        surface.light = world.getLightBrightnessForSkyBlocks(x, y, z, 0);
        boolean pane = shape != 0;
        for (GlassSurface.Face face : surface.faces) {
            ForgeDirection side = face.side;
            int nx = x + side.offsetX;
            int ny = y + side.offsetY;
            int nz = z + side.offsetZ;
            boolean known = chunks.hasColumn(nx, nz);
            Block neighbor = known ? world.getBlock(nx, ny, nz) : null;
            face.visible = known && !neighbor.isOpaqueCube()
                    && (pane && !face.horizontal() || !GlassSurface.supports(neighbor));
            int exposedY = face.horizontal() ? y + 1 : y;
            face.exposed = face.visible && side != ForgeDirection.DOWN
                    && world.getPrecipitationHeight(nx, nz) <= exposedY;
            face.inside = face.visible && !face.horizontal() && !face.exposed
                    && !neighbor.getMaterial().blocksMovement();
            if (face.visible && face.side != ForgeDirection.DOWN) findSpills(surface, face);
        }
    }

    /**
     * Which blocks around a window edge frost and sand creep onto: beside it in
     * the plane, or across the corner in front of it (a sill, a reveal, the glass
     * of another window at an angle). A pane edge meets the block beside it in
     * the middle of that block's face, so it only has the corner kind.
     */
    private void findSpills(GlassSurface surface, GlassSurface.Face face) {
        face.coplanarSpill = 0;
        face.cornerSpill = 0;
        boolean pane = surface.shape != 0;
        int nx = face.side.offsetX, ny = face.side.offsetY, nz = face.side.offsetZ;
        for (int i = 0; i < RIM_EDGES.length; i++) {
            // A pane arm that stops at the middle of the cell touches nothing there.
            if (pane && i < 2 && (i == 0 ? face.minU > 0f : face.maxU < 1f)) continue;
            int ex = face.edgeStepX(i), ey = face.edgeStepY(i), ez = face.edgeStepZ(i);
            int bx = surface.x + ex, by = surface.y + ey, bz = surface.z + ez;
            if (pane) {
                if (!face.horizontal() && isCube(bx, by, bz)) face.cornerSpill |= RIM_EDGES[i];
                continue;
            }
            if (isCube(bx, by, bz) && !isOpaque(bx + nx, by + ny, bz + nz)) face.coplanarSpill |= RIM_EDGES[i];
            // Roof snow and sand only spread sideways onto the tops beside it.
            if (!face.horizontal() && isCube(bx + nx, by, bz + nz)) face.cornerSpill |= RIM_EDGES[i];
        }
    }

    /** A full cube face to creep onto: an opaque wall or a glass block (not a pane). */
    private boolean isCube(int x, int y, int z) {
        if (!ChunkGeometry.isInsideHeight(y) || !chunks.hasBlock(x, y, z)) return false;
        Block block = world.getBlock(x, y, z);
        if (GlassSurface.supports(block)) return !(block instanceof BlockPane);
        return block.isOpaqueCube() && block.renderAsNormalBlock();
    }

    private boolean isOpaque(int x, int y, int z) {
        return ChunkGeometry.isInsideHeight(y) && chunks.hasBlock(x, y, z) && world.getBlock(x, y, z).isOpaqueCube();
    }

    private boolean placedNearby(int x, int z) {
        int dx = x - centerX, dz = z - centerZ;
        return scannedAround && dx * dx + dz * dz < PLACED_RADIUS * PLACED_RADIUS;
    }

    /** An opaque block close by with a side the rain can reach. */
    private boolean wettable(Block block, int x, int y, int z, int dx, int dz) {
        if (!settings.rain().wetBlocks() || dx * dx + dz * dz > WET_RADIUS * WET_RADIUS
                || !block.isOpaqueCube() || !block.renderAsNormalBlock()) return false;
        GlassSurface known = glass.get(key(x, y, z));
        if ((known == null || !known.solid) && solidSurfaces >= MAX_SOLID_SURFACES) return false;
        for (ForgeDirection side : GlassSurface.SIDES) {
            int nx = x + side.offsetX, nz = z + side.offsetZ;
            if (!chunks.hasColumn(nx, nz)) continue;
            Block neighbor = world.getBlock(nx, y, nz);
            if (!neighbor.isOpaqueCube() && !GlassSurface.supports(neighbor)
                    && world.getPrecipitationHeight(nx, nz) <= y) return true;
        }
        return false;
    }

    private void refreshSolid(int x, int y, int z, Block block) {
        long key = key(x, y, z);
        GlassSurface surface = glass.get(key);
        if (surface == null || !surface.solid || surface.block != block) {
            surface = new GlassSurface(x, y, z, block, 0, true);
            glass.put(key, surface);
        }
        // An opaque block is dark inside: its decals take the light of the open air beside it.
        surface.light = 0;
        surface.openBelow = y > 0 && !world.getBlock(x, y - 1, z).getMaterial().blocksMovement();
        for (GlassSurface.Face face : surface.faces) {
            ForgeDirection side = face.side;
            int nx = x + side.offsetX;
            int nz = z + side.offsetZ;
            boolean known = chunks.hasColumn(nx, nz);
            Block neighbor = known ? world.getBlock(nx, y + side.offsetY, nz) : null;
            face.visible = known && !neighbor.isOpaqueCube() && !GlassSurface.supports(neighbor);
            face.exposed = face.visible && !face.horizontal() && world.getPrecipitationHeight(nx, nz) <= y;
            face.inside = false;
            if (face.visible) {
                surface.light = Math.max(surface.light,
                        world.getLightBrightnessForSkyBlocks(nx, y + side.offsetY, nz, 0));
            }
        }
        if (surface.openBelow) {
            surface.light = Math.max(surface.light, world.getLightBrightnessForSkyBlocks(x, y - 1, z, 0));
        }
    }

    private void updateClimate() {
        long epoch = ++climateEpoch;
        for (GlassSurface first : glass.values()) {
            if (first.climateEpoch == epoch) continue;
            if (first.solid) {
                first.climateEpoch = epoch;
                first.climate = climateAt(first.x, first.z);
                continue;
            }
            connectedGlass.add(first);
            first.climateEpoch = epoch;
            Arrays.fill(climateVotes, 0);
            for (int i = 0; i < connectedGlass.size(); i++) {
                GlassSurface surface = connectedGlass.get(i);
                for (GlassSurface.Face face : surface.faces) {
                    if (face.exposed) {
                        PrecipitationType type = climateAt(surface.x + face.side.offsetX,
                                surface.z + face.side.offsetZ);
                        climateVotes[type.ordinal()]++;
                    }
                }
                for (ForgeDirection side : NEIGHBORS) {
                    int y = surface.y + side.offsetY;
                    if (!ChunkGeometry.isInsideHeight(y) || !surface.touches(side)) continue;
                    GlassSurface adjacent = glass.get(key(surface.x + side.offsetX, y, surface.z + side.offsetZ));
                    if (adjacent != null && !adjacent.solid && adjacent.climateEpoch != epoch
                            && adjacent.touches(side.getOpposite())) {
                        adjacent.climateEpoch = epoch;
                        connectedGlass.add(adjacent);
                    }
                }
            }
            // Choose one incoming precipitation type for the whole connected window.
            PrecipitationType prevailing = PrecipitationType.NONE;
            int votes = 0;
            for (PrecipitationType candidate : CLIMATES) {
                if (candidate == PrecipitationType.NONE) continue;
                int count = climateVotes[candidate.ordinal()];
                if (count > votes) {
                    prevailing = candidate;
                    votes = count;
                }
            }
            for (GlassSurface surface : connectedGlass) {
                surface.climate = prevailing;
                weighNeighbourhood(surface);
                for (GlassSurface.Face face : surface.faces) {
                    if (!face.horizontal() && (face.exposed || face.inside)) {
                        face.frostRim = windowRim(surface, face);
                    } else if (face.side == ForgeDirection.UP && face.exposed) {
                        face.frostRim = roofRim(surface);
                    }
                }
                if (surface.settleOnClimate) settle(surface);
            }
            connectedGlass.clear();
        }
    }

    /** The centre plus rings of points around it, out to the climate blend radius. */
    private static int[][] blendOffsets() {
        int[][] offsets = new int[1 + BLEND_RINGS.length * BLEND_RING_SAMPLES][];
        offsets[0] = new int[] { 0, 0 };
        int index = 1;
        for (double ring : BLEND_RINGS) {
            for (int i = 0; i < BLEND_RING_SAMPLES; i++) {
                double angle = Math.PI * 2.0 * i / BLEND_RING_SAMPLES;
                offsets[index++] = new int[] {
                        (int) Math.round(Math.cos(angle) * ring), (int) Math.round(Math.sin(angle) * ring) };
            }
        }
        return offsets;
    }

    /**
     * How much of the neighbourhood is cold and how much is desert: 1 deep in a
     * zone, falling across a climate border. Frost and sand follow these shares,
     * not the window's own vote, so they thin out over the border and reach a
     * little into the rain side instead of stopping at one window.
     */
    private void weighNeighbourhood(GlassSurface surface) {
        int snow = 0, sand = 0;
        for (int[] offset : BLEND_OFFSETS) {
            PrecipitationType type = climateAt(surface.x + offset[0], surface.z + offset[1]);
            if (type == PrecipitationType.SNOW) snow++;
            else if (type == PrecipitationType.SAND) sand++;
        }
        surface.snowShare = snow / (float) BLEND_OFFSETS.length;
        surface.sandShare = sand / (float) BLEND_OFFSETS.length;
    }

    private PrecipitationType climateAt(int x, int z) {
        PrecipitationType type = climateView.precipitation(x, z);
        if (type == PrecipitationType.NONE && traits.isDesert(climateView.biome(x, z))) {
            return PrecipitationType.SAND;
        }
        return type;
    }

    /**
     * Outer edges of a snowed glass roof (u along x, v along z): where the top
     * of this block does not continue into the top of a neighbouring pane of
     * the same window. Snow banks up against those edges.
     */
    private int roofRim(GlassSurface surface) {
        int edges = 0;
        for (int i = 0; i < RIM_EDGES.length; i++) {
            int step = (i & 1) == 0 ? -1 : 1;
            boolean alongU = i < 2;
            GlassSurface adjacent = glass.get(key(surface.x + (alongU ? step : 0), surface.y,
                    surface.z + (alongU ? 0 : step)));
            boolean joins = false;
            if (adjacent != null && !adjacent.solid && adjacent.climateEpoch == surface.climateEpoch) {
                for (GlassSurface.Face next : adjacent.faces) {
                    if (next.visible && next.exposed && next.side == ForgeDirection.UP) {
                        joins = true;
                        break;
                    }
                }
            }
            if (!joins) edges |= RIM_EDGES[i];
        }
        return edges;
    }

    private int windowRim(GlassSurface surface, GlassSurface.Face face) {
        int edges = 0;
        for (int i = 0; i < RIM_EDGES.length; i++) {
            int step = (i & 1) == 0 ? -1 : 1;
            boolean horizontal = i < 2;
            GlassSurface adjacent = glass.get(key(surface.x + (horizontal && face.alongX() ? step : 0),
                    surface.y + (horizontal ? 0 : step), surface.z + (horizontal && !face.alongX() ? step : 0)));
            // Vertical faces have v=0..1. Across a pane arm, join only where the two ends touch.
            boolean joins = false;
            if (adjacent != null && !adjacent.solid && ChunkGeometry.isInsideHeight(surface.y + (horizontal ? 0 : step))
                    && adjacent.climateEpoch == surface.climateEpoch) {
                for (GlassSurface.Face next : adjacent.faces) {
                    // Out in the weather next to sheltered glass is still an edge: frost and sand stop there.
                    if (!next.visible || next.side != face.side || next.plane != face.plane
                            || next.exposed != face.exposed) continue;
                    if (sharesEdge(face, next, horizontal, step)) {
                        joins = true;
                        break;
                    }
                }
            }
            if (!joins) edges |= RIM_EDGES[i];
        }
        return edges;
    }

    private static boolean sharesEdge(GlassSurface.Face face, GlassSurface.Face next, boolean horizontal, int step) {
        if (!horizontal) return next.minU <= face.minU && next.maxU >= face.maxU;
        if (step < 0) return face.minU == 0f && next.maxU == 1f;
        return face.maxU == 1f && next.minU == 0f;
    }

    /**
     * Glass found while the weather was already on: it has been frozen, dusted
     * and framed all along, so it shows that state at once instead of growing it.
     */
    private void settle(GlassSurface surface) {
        surface.settleOnClimate = false;
        boolean exposed = false;
        for (GlassSurface.Face face : surface.faces) {
            face.frost = face.previousFrost = frostTarget(surface, face);
            face.outside = face.previousOutside = face.exposed ? 1f : 0f;
            for (int i = 0; i < RIM_EDGES.length; i++) {
                face.rimLevel[i] = face.previousRimLevel[i] = (face.frostRim & RIM_EDGES[i]) != 0 ? 1f : 0f;
            }
            exposed |= face.exposed;
        }
        surface.sand = rain > 0f && exposed && settings.doSandParticles() ? surface.sandShare : 0f;
        surface.roofSnow = rain > 0f && hasRoof(surface) ? ROOF_SNOW_SETTLED * surface.snowShare : 0f;
    }

    /** An open top face that snow can settle on. */
    private static boolean hasRoof(GlassSurface surface) {
        for (GlassSurface.Face face : surface.faces) {
            if (face.side == ForgeDirection.UP && face.visible && face.exposed) return true;
        }
        return false;
    }

    /** Frost a face tends to: a faint pattern in calm cold, full while it snows. */
    private float frostTarget(GlassSurface surface, GlassSurface.Face face) {
        if (!face.exposed && !face.inside) return 0f;
        return (FROST_CALM + (1f - FROST_CALM) * rain) * surface.snowShare;
    }

    private float sideChance(GlassSurface.Face face) {
        float windward = -airflow.x() * face.side.offsetX - airflow.z() * face.side.offsetZ;
        return SIDE_CHANCE_BASE + Math.max(0f, Math.min(SIDE_CHANCE_WIND_MAX, windward * SIDE_CHANCE_WIND_GAIN));
    }

    private boolean updateWeather(GlassSurface surface, float rainDensity) {
        boolean desert = rain > 0f && settings.doSandParticles() && surface.sandShare > 0f;
        boolean exposed = false;
        boolean frost = false;
        for (GlassSurface.Face face : surface.faces) {
            face.previousFrost = face.frost;
            face.previousOutside = face.outside;
            System.arraycopy(face.rimLevel, 0, face.previousRimLevel, 0, RIM_EDGES.length);
            float target = frostTarget(surface, face);
            if (face.frost < target) {
                face.frost = Math.min(target, face.frost + FROST_GROWTH + rain * FROST_GROWTH_PER_RAIN);
            } else {
                float loss = surface.snowShare > 0f ? FROST_RECEDE : FROST_MELT;
                face.frost = Math.max(target, face.frost - loss);
            }
            face.outside = approach(face.outside, face.exposed ? 1f : 0f, EXPOSURE_EASE);
            for (int i = 0; i < RIM_EDGES.length; i++) {
                face.rimLevel[i] = approach(face.rimLevel[i], (face.frostRim & RIM_EDGES[i]) != 0 ? 1f : 0f, RIM_EASE);
            }
            frost |= face.frost > 0f;
            if (!face.exposed) continue;
            exposed = true;
            if (rain <= 0f || surface.climate == PrecipitationType.SAND) continue;
            float sideChance = sideChance(face);
            if (surface.climate == PrecipitationType.SNOW) {
                if (settings.doSnowParticles() && flakes.size() < MAX_FLAKES && random.nextFloat()
                        < rain * (face.horizontal() ? FLAKE_TOP_CHANCE : sideChance * FLAKE_SIDE_GAIN)) {
                    flakes.add(new Flake(surface, face, random));
                }
            } else if (surface.climate == PrecipitationType.RAIN && settings.doRainParticles()
                    && settings.doStreakParticles()) {
                if (face.horizontal()) {
                    if (impacts.size() < MAX_IMPACTS
                            && random.nextFloat() < rainDensity * face.width() * face.depth() * 0.14f) {
                        impacts.add(new Impact(surface, face, settings.doSplashParticles(), random));
                    }
                } else if (drops.size() < MAX_DROPS && face.beads < MAX_BEADS_PER_FACE
                        && random.nextFloat() < rainDensity * (sideChance + BASE_SIDE_RAIN_CHANCE) * face.width()) {
                    drops.add(new Drop(surface, face, point(face.minU, face.maxU, random),
                            point(face.minV, face.maxV, random),
                            DROP_WAIT_MIN + random.nextInt(DROP_WAIT_SPREAD), random));
                }
            }
        }
        float sandTarget = desert && exposed ? surface.sandShare : 0f;
        surface.sand = surface.sand < sandTarget ? Math.min(sandTarget, surface.sand + rain * SAND_BUILD_RATE)
                : Math.max(sandTarget, surface.sand - SAND_CLEAR_RATE);
        if (surface.snowShare > 0f && hasRoof(surface)) {
            if (surface.roofSnow < surface.snowShare) {
                surface.roofSnow = Math.min(surface.snowShare, surface.roofSnow + rain * ROOF_SNOW_GROWTH);
            }
        } else {
            surface.roofSnow = Math.max(0f, surface.roofSnow - ROOF_SNOW_MELT);
        }
        return frost || surface.sand > 0f || surface.roofSnow > 0f;
    }

    /** Sparse drops on the rain-exposed sides of an opaque block; overhangs feed their drip edge. */
    private void wet(GlassSurface surface, float rainDensity) {
        if (rainDensity <= 0f || surface.climate != PrecipitationType.RAIN || !settings.rain().wetBlocks()
                || !settings.doRainParticles() || !settings.doStreakParticles()) return;
        float share = surface.openBelow ? WET_OVERHANG_SHARE : WET_WALL_SHARE;
        for (GlassSurface.Face face : surface.faces) {
            if (!face.exposed || face.beads >= MAX_WET_BEADS || drops.size() >= MAX_DROPS) continue;
            if (random.nextFloat() < rainDensity * (sideChance(face) + BASE_SIDE_RAIN_CHANCE) * face.width() * share) {
                drops.add(new Drop(surface, face, point(face.minU, face.maxU, random),
                        point(face.minV, surface.openBelow ? OVERHANG_START_HIGH : face.maxV, random),
                        DROP_WAIT_MIN + random.nextInt(DROP_WAIT_SPREAD), random));
            }
        }
    }

    private static float approach(float value, float target, float step) {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    /** The glass block next to {@code from} along the plane of a vertical face: du along u, dv along y. */
    GlassSurface besides(GlassSurface from, GlassSurface.Face face, int du, int dv) {
        int y = from.y + dv;
        if (!ChunkGeometry.isInsideHeight(y)) return null;
        GlassSurface next = glass.get(key(from.x + (face.alongX() ? du : 0), y, from.z + (face.alongX() ? 0 : du)));
        return next == null || next.solid ? null : next;
    }

    /**
     * Fogs the room side of the nearest pane in front of the mouth. Where the
     * player looks does not matter: breath reaches whatever glass is close.
     */
    private boolean breathe(EntityLivingBase camera) {
        if (world.getPrecipitationHeight(centerX, centerZ) <= centerY) return false;
        Vec3 eye = camera.getPosition(1f);
        double mouthX = eye.xCoord, mouthY = eye.yCoord - MOUTH_DROP, mouthZ = eye.zCoord;
        int baseX = MathHelper.floor_double(mouthX);
        int baseY = MathHelper.floor_double(mouthY);
        int baseZ = MathHelper.floor_double(mouthZ);
        GlassSurface nearestGlass = null;
        GlassSurface.Face nearestFace = null;
        double nearest = BREATH_REACH;
        for (int dx = -BREATH_SEARCH; dx <= BREATH_SEARCH; dx++) {
            for (int dy = -BREATH_SEARCH; dy <= BREATH_SEARCH; dy++) {
                for (int dz = -BREATH_SEARCH; dz <= BREATH_SEARCH; dz++) {
                    GlassSurface surface = glass.get(key(baseX + dx, baseY + dy, baseZ + dz));
                    if (surface == null || surface.solid) continue;
                    for (GlassSurface.Face face : surface.faces) {
                        if (!face.inside || !face.faces(surface, mouthX, mouthY, mouthZ)) continue;
                        float u = (float) (face.alongX() ? mouthX - surface.x : mouthZ - surface.z);
                        float v = (float) (mouthY - surface.y);
                        if (u < face.minU || u > face.maxU || v < face.minV || v > face.maxV) continue;
                        double distance = Math.abs((face.alongX() ? mouthZ - surface.z : mouthX - surface.x)
                                - face.plane);
                        if (distance >= nearest) continue;
                        nearest = distance;
                        nearestGlass = surface;
                        nearestFace = face;
                    }
                }
            }
        }
        if (nearestFace == null) return false;
        float u = (float) (nearestFace.alongX() ? mouthX - nearestGlass.x : mouthZ - nearestGlass.z);
        float v = (float) (mouthY - nearestGlass.y);
        float fade = (float) Math.max(0.0, (nearest - BREATH_FULL_REACH) / (BREATH_REACH - BREATH_FULL_REACH));
        float strength = 1f - (1f - BREATH_FAR_STRENGTH) * Math.min(1f, fade);
        breaths.add(new Breath(nearestGlass, nearestFace, u + spread(), v + spread(),
                nearestGlass.climate == PrecipitationType.SNOW, strength));
        return true;
    }

    private float spread() {
        return (random.nextFloat() * 2f - 1f) * BREATH_SPREAD;
    }

    /** The nearest recent raindrop impact on an exterior face. */
    public Vec3 rainContact(Entity camera) {
        double nearest = 16.0;
        Vec3 contact = null;
        for (Impact impact : impacts) {
            if (impact.age > 6) continue;
            double x = impact.face.x(impact.glass, impact.u, 0.015f);
            double y = impact.face.y(impact.glass, impact.v, 0.015f);
            double z = impact.face.z(impact.glass, impact.u, impact.v, 0.015f);
            double distance = camera.getDistanceSq(x, y, z);
            if (distance < nearest) {
                nearest = distance;
                contact = Vec3.createVectorHelper(x, y, z);
            }
        }
        for (Drop drop : drops) {
            if (drop.age > 8 || !drop.face.exposed) continue;
            double x = drop.face.x(drop.glass, drop.u, 0.015f);
            double y = drop.face.y(drop.glass, drop.v, 0.015f);
            double z = drop.face.z(drop.glass, drop.u, drop.v, 0.015f);
            double distance = camera.getDistanceSq(x, y, z);
            if (distance < nearest) {
                nearest = distance;
                contact = Vec3.createVectorHelper(x, y, z);
            }
        }
        return contact;
    }

    private boolean advance(Drop drop) {
        if (drop.glass.climate != PrecipitationType.RAIN || !contains(drop.glass, drop.face)) return false;
        drop.previousV = drop.v;
        drop.age++;
        if (drop.age < drop.wait || drop.edgeWait > 0 && --drop.edgeWait > 0) return true;
        if (drop.v == 0f) {
            GlassSurface below = drop.glass.y > 0
                    ? glass.get(key(drop.glass.x, drop.glass.y - 1, drop.glass.z)) : null;
            GlassSurface.Face next = below == null ? null : below.continuation(drop.face, drop.u);
            if (next != null && below.climate != PrecipitationType.RAIN) return false;
            if (next == null) {
                collectAtRim(drop);
                return false;
            }
            drop.face.beads--;
            drop.glass = below;
            drop.face = next;
            drop.face.beads++;
            drop.v = drop.previousV = 1f;
            return true;
        }
        float speed = Math.min(drop.speed, 0.005f + drop.v * 0.32f) * (drop.glass.solid ? WET_SLIDE_SHARE : 1f);
        drop.v = Math.max(0f, drop.v - speed);
        if (drop.v == 0f) drop.edgeWait = 5 + random.nextInt(9);
        return true;
    }

    private void collectAtRim(Drop drop) {
        GlassSurface glass = drop.glass;
        GlassSurface.Face face = drop.face;
        float position = (drop.u - face.minU) / face.width();
        int segment = Math.min(EDGE_SEGMENTS - 1, (int) (position * EDGE_SEGMENTS));
        if (face.hangingDrops == null) face.hangingDrops = new EdgeDrop[EDGE_SEGMENTS];
        EdgeDrop hanging = face.hangingDrops[segment];
        if (hanging != null) {
            hanging.feed(drop.sprite + 1);
            return;
        }
        if (edgeDrops.size() >= MAX_EDGE_DROPS || !openBelow(glass, face, drop.u, -RIM_CLEARANCE, RIM_CLEARANCE)) {
            return;
        }
        float inset = glass.shape == 0 ? -0.1f : -0.045f;
        boolean clearUnderside = openBelow(glass, face, drop.u, -RIM_CLEARANCE, inset);
        EdgeDrop edge = new EdgeDrop(glass, face, drop.u, segment, drop.sprite + 1,
                clearUnderside ? inset : RIM_CLEARANCE, random);
        face.hangingDrops[segment] = edge;
        edgeDrops.add(edge);
    }

    private boolean advance(EdgeDrop drop) {
        if (drop.glass.climate != PrecipitationType.RAIN || !contains(drop.glass, drop.face)) return false;
        drop.previousV = drop.v;
        drop.previousLift = drop.lift;
        if (!drop.falling) {
            float progress = Math.min(1f, ++drop.age / (float) drop.hangTicks);
            drop.lift = RIM_CLEARANCE + (drop.inset - RIM_CLEARANCE) * progress;
            drop.v = -RIM_CLEARANCE - progress * 0.045f;
            if (progress >= 1f) {
                drop.releaseRim();
                drop.falling = true;
            }
            return true;
        }
        drop.speed = Math.min(0.17f, drop.speed + 0.022f);
        drop.v -= drop.speed;
        return drop.v > -EdgeDrop.MAX_FALL
                && openBelow(drop.glass, drop.face, drop.u, drop.v, drop.lift);
    }

    private boolean openBelow(GlassSurface glass, GlassSurface.Face face, float u, float v, float lift) {
        int x = MathHelper.floor_double(face.x(glass, u, lift));
        int y = MathHelper.floor_double(face.y(glass, v, lift));
        int z = MathHelper.floor_double(face.z(glass, u, v, lift));
        if (!chunks.hasBlock(x, y, z)) return false;
        Block block = world.getBlock(x, y, z);
        return !block.getMaterial().blocksMovement() && !block.getMaterial().isLiquid();
    }

    private boolean advance(Impact impact) {
        if (impact.glass.climate != PrecipitationType.RAIN || !contains(impact.glass, impact.face)
                || !impact.face.exposed) return false;
        if (++impact.age < Impact.LIFE) return true;
        if (impact.outlet != null && impact.outlet.visible && drops.size() < MAX_DROPS) {
            drops.add(new Drop(impact.glass, impact.outlet, impact.outletU, 1f, 0, random));
        }
        return false;
    }

    private boolean contains(GlassSurface surface, GlassSurface.Face face) {
        return face.visible && glass.get(key(surface.x, surface.y, surface.z)) == surface;
    }

    private static long key(int x, int y, int z) {
        // The entire 1.7.10 world fits into two signed 26-bit coordinates and an 8-bit height.
        return ((long) x & 0x3FFFFFF) << 34 | ((long) z & 0x3FFFFFF) << 8 | (y & 255L);
    }

    private static float point(float min, float max, Random random) {
        return min + (max - min) * (0.08f + random.nextFloat() * 0.84f);
    }

    /** A patch of condensation where the camera breathes on the room side of a pane. */
    static final class Breath {
        private static final int LIFE = 60;
        /** Cold glass keeps the fog longer. */
        private static final int COLD_LIFE = 110;
        final GlassSurface glass;
        final GlassSurface.Face face;
        final float u, v;
        final boolean cold;
        /** 1 right at the pane, less from farther away: fainter and more diffuse. */
        final float strength;
        final int life;
        int age;

        Breath(GlassSurface glass, GlassSurface.Face face, float u, float v, boolean cold, float strength) {
            this.glass = glass;
            this.face = face;
            this.u = u;
            this.v = v;
            this.cold = cold;
            this.strength = strength;
            this.life = cold ? COLD_LIFE : LIFE;
        }
    }

    static final class Drop {
        GlassSurface glass;
        GlassSurface.Face face;
        final float u, speed;
        final float opacity;
        final int wait, sprite;
        float v, previousV;
        int age, edgeWait;

        Drop(GlassSurface glass, GlassSurface.Face face, float u, float v, int wait, Random random) {
            this.glass = glass;
            this.face = face;
            this.u = u;
            this.v = this.previousV = v;
            this.wait = wait;
            face.beads++;
            speed = 0.020f + random.nextFloat() * 0.028f;
            float size = random.nextFloat();
            // Beads on stone stay small: big ones would run off at once.
            sprite = size < 0.48f || glass.solid ? 0 : size < 0.86f ? 1 : 2;
            opacity = 0.23f + 0.49f * random.nextFloat() * random.nextFloat();
        }
    }

    static final class EdgeDrop {
        static final float MAX_FALL = 1.15f;
        final GlassSurface glass;
        final GlassSurface.Face face;
        final float u, inset;
        final float opacity;
        final int segment;
        float lift = RIM_CLEARANCE, previousLift = RIM_CLEARANCE;
        float v = -RIM_CLEARANCE, previousV = -RIM_CLEARANCE, speed;
        int age, hangTicks, water;
        boolean falling;

        EdgeDrop(GlassSurface glass, GlassSurface.Face face, float u, int segment, int water,
                float inset, Random random) {
            this.glass = glass;
            this.face = face;
            this.u = u;
            this.segment = segment;
            this.water = water;
            this.inset = inset;
            this.opacity = 0.5f + random.nextFloat() * 0.32f;
            hangTicks = 10 + random.nextInt(10);
        }

        void feed(int amount) {
            water += amount;
            if (water >= 5) hangTicks = Math.min(hangTicks, age + 3);
        }

        void releaseRim() {
            if (face.hangingDrops[segment] == this) face.hangingDrops[segment] = null;
        }
    }

    static final class Impact {
        static final int LIFE = 13;
        final GlassSurface glass;
        final GlassSurface.Face face, outlet;
        final float u, v, outletU, edgeU, edgeV;
        final boolean splash;
        int age;

        Impact(GlassSurface glass, GlassSurface.Face top, boolean splash, Random random) {
            this.glass = glass;
            this.face = top;
            this.splash = splash;
            u = point(top.minU, top.maxU, random);
            v = point(top.minV, top.maxV, random);
            GlassSurface.Face nearest = null;
            float bestDistance = Float.MAX_VALUE;
            for (GlassSurface.Face side : glass.faces) {
                if (side.horizontal() || !side.visible) continue;
                float across = side.alongX() ? u : v;
                float normal = side.alongX() ? v : u;
                boolean connected = across >= side.minU && across <= side.maxU
                        && (side.alongX() ? side.plane >= top.minV && side.plane <= top.maxV
                        : side.plane >= top.minU && side.plane <= top.maxU);
                if (!connected) continue;
                float sidePlane = runoffEdge(top, side);
                float distance = Math.abs(normal - sidePlane);
                if (distance < bestDistance) {
                    nearest = side;
                    bestDistance = distance;
                }
            }
            outlet = nearest;
            outletU = nearest == null || nearest.alongX() ? u : v;
            edgeU = nearest == null || nearest.alongX() ? u : runoffEdge(top, nearest);
            edgeV = nearest == null || !nearest.alongX() ? v : runoffEdge(top, nearest);
        }

        private static float runoffEdge(GlassSurface.Face top, GlassSurface.Face side) {
            if (side.alongX()) return side.side.offsetZ < 0 ? top.minV : top.maxV;
            return side.side.offsetX < 0 ? top.minU : top.maxU;
        }
    }

    static final class Flake {
        /** Ticks a flake takes to melt away at the end of its life. */
        static final int FADE_TICKS = 24;
        private static final int MIN_LIFE = 90;
        private static final int LIFE_SPREAD = 170;
        final GlassSurface glass;
        final GlassSurface.Face face;
        final float u, v, size;
        final int life, sprite;
        int age;

        Flake(GlassSurface glass, GlassSurface.Face face, Random random) {
            this.glass = glass;
            this.face = face;
            u = point(face.minU, face.maxU, random);
            v = point(face.minV, face.maxV, random);
            size = 0.054f + random.nextFloat() * 0.060f;
            life = MIN_LIFE + random.nextInt(LIFE_SPREAD);
            sprite = random.nextInt(AtlasFrames.SNOW_FLAKES);
        }
    }
}
