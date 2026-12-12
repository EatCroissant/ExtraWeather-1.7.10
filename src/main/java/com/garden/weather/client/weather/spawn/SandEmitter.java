package com.garden.weather.client.weather.spawn;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.wind.WindVector;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.BiomeTraits;
import com.garden.weather.client.world.climate.ClimateBlend;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.ParticleSink;
import com.garden.weather.particle.atmospheric.SandstormVeilFX;
import com.garden.weather.particle.atmospheric.ShrubFX;
import com.garden.weather.particle.dust.DesertDustMoteFX;
import com.garden.weather.particle.dust.DustFX;
import com.garden.weather.particle.fog.DesertGroundFogFX;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;

import java.util.Random;

/**
 * Desert storm emitter: active while the camera stands in a desert biome.
 * Reads the world only through {@link WorldView}.
 *
 * Sand has strong horizontal advection, so a circle around the camera is
 * emptied on the leeward side. Two populations are kept every tick:
 * 1. a local fill around the camera, biased toward the player;
 * 2. an up-wind feeder corridor, back-traced from the camera by the wind
 *    speed and a share of the particle lifetime, that keeps sending sand
 *    through the camera volume.
 */
@SideOnly(Side.CLIENT)
public final class SandEmitter implements WeatherSubsystem {

    private static final double FULL_TURN = Math.PI * 2.0;
    private static final float PERCENT = 100.0f;
    private static final float FULL_RAIN = 1.0f;
    private static final double EPSILON = 1.0e-4;

    // --- Attempt budget -----------------------------------------------------
    private static final int MAX_SURFACE_ATTEMPTS = 120;
    private static final int MIN_SURFACE_ATTEMPTS = 18;
    /** Share of the configured particle density used for surface sand. */
    private static final float SURFACE_ATTEMPT_SHARE = 0.72f;
    /** Extra attempts per block moved against the wind in one tick. */
    private static final double MOVEMENT_BOOST_PER_BLOCK = 24.0;
    /** Share of surface attempts that go to the up-wind feeder. */
    private static final double FEEDER_FRACTION = 0.38;
    private static final int MIN_FEEDER_ATTEMPTS = 6;
    private static final int MIN_LOCAL_ATTEMPTS = 1;
    /** The storm keeps at least this radius even with a tiny particle radius. */
    private static final float MIN_RADIUS = 10.0f;

    // --- Local fill ---------------------------------------------------------
    private static final double LOCAL_MIN_DISTANCE = 0.75;
    /** Higher exponents pull samples toward the player. */
    private static final double LOCAL_BIAS_EXPONENT = 1.72;
    /** Ticks a local sample drifts before it reaches its target. */
    private static final double LOCAL_TRAVEL_TICKS = 28.0;
    private static final double SOURCE_TRAVEL_MIN = 0.75;
    private static final double SOURCE_TRAVEL_SPREAD = 0.50;

    // --- Feeder corridor ----------------------------------------------------
    private static final double SURFACE_FEEDER_TICKS = 85.0;
    private static final float FEEDER_NEAR_MIN = 0.28f;
    private static final float FEEDER_NEAR_SPREAD = 0.28f;
    private static final double FEEDER_LATERAL_SHARE = 0.90;
    /** The corridor never gets shorter than this share of the radius. */
    private static final double FEEDER_MIN_TRAVEL_SHARE = 0.85;
    private static final double FEEDER_TRAVEL_MIN = 0.65;
    private static final double FEEDER_TRAVEL_SPREAD = 0.70;
    private static final double FEEDER_UPSTREAM_OFFSET_SHARE = 0.35;
    private static final double FEEDER_UPSTREAM_MIN = 0.35;
    private static final double FEEDER_UPSTREAM_PHASE_GAIN = 0.90;
    /** Along-wind jitter that hides the seam between local fill and feeder. */
    private static final double FEEDER_ALONG_JITTER_SHARE = 0.35;

    // --- Surface particles --------------------------------------------------
    private static final double SURFACE_HEIGHT_SPREAD = 0.45;
    private static final float SAND_CHANCE_BASE = 0.52f;
    private static final float SAND_CHANCE_NEAR_GAIN = 1.00f;
    private static final float BIG_DUST_CHANCE_BASE = 0.08f;
    private static final float BIG_DUST_CHANCE_NEAR_GAIN = 0.30f;
    private static final double BIG_DUST_HEIGHT_SPREAD = 0.45;
    /** Shrubs roll only in the outer part of the storm. */
    private static final float SHRUB_MAX_NEAR_FACTOR = 0.45f;
    private static final double BLOCK_CENTER = 0.5;

    // --- Ground haze --------------------------------------------------------
    private static final int SURFACE_HAZE_PER_TICK = 6;
    private static final double HAZE_RADIUS_SHARE = 0.85;
    private static final double HAZE_FEEDER_TICKS = 55.0;
    private static final double HAZE_PHASE_JITTER = 0.8;
    private static final double HAZE_MIN_DISTANCE = 2.0;
    private static final double HAZE_LOCAL_RADIUS_SHARE = 0.82;
    private static final double HAZE_BIAS_EXPONENT = 1.42;
    private static final double HAZE_SPREAD = 1.0;
    private static final double HAZE_SURFACE_OFFSET = 0.1;

    // --- Veil ---------------------------------------------------------------
    private static final int VEIL_PER_TICK = 9;
    private static final int VEIL_LOCAL_PER_TICK = 5;
    private static final double VEIL_PHASE_JITTER = 0.7;
    private static final double VEIL_MIN_DISTANCE = 1.2;
    private static final double VEIL_MAX_LOCAL_RADIUS = 13.0;
    private static final double VEIL_LOCAL_RADIUS_SHARE = 0.62;
    private static final double VEIL_BIAS_EXPONENT = 2.10;
    /**
     * The veil is a layer over the ground, not around the eye: anchored to the
     * camera height it floated level with a player on a hill and showed as
     * blotches against the sky. Layer = surface + lift .. + height.
     */
    private static final double VEIL_GROUND_LIFT = 0.2;
    private static final double VEIL_LOCAL_HEIGHT = 3.8;
    private static final double VEIL_FEEDER_TICKS = 65.0;
    private static final double VEIL_FEEDER_HEIGHT = 4.2;

    private final ParticleEnvironment env;
    private final WeatherSettings settings;
    private final WorldView view;
    private final ParticleSink sink;
    private final BiomeTraits traits;
    private final Random random = new Random();
    private final ClimateBlend blend = new ClimateBlend(random);
    private int hazePhase;
    private int veilPhase;
    private boolean hasLastPosition;
    private double lastX;
    private double lastZ;

    public SandEmitter(ParticleEnvironment env, BiomeTraits traits) {
        this.env = env;
        this.settings = env.settings();
        this.view = env.view();
        this.sink = env.sink();
        this.traits = traits;
    }

    @Override
    public String name() {
        return "desert";
    }

    @Override
    public void tick(TickContext ctx) {
        WorldClient world = ctx.world();
        if (!ctx.desertActive() || (!world.isRaining() && !settings.alwaysRaining())) {
            hasLastPosition = false;
            return;
        }
        Entity camera = ctx.view();
        float radius = Math.max(MIN_RADIUS, settings.particleRadius());
        WindBasis wind = windBasis(camera);

        int attempts = surfaceAttempts(world, camera, wind);
        int feederCount = Math.max(MIN_FEEDER_ATTEMPTS, (int) Math.round(attempts * FEEDER_FRACTION));
        int localCount = Math.max(MIN_LOCAL_ATTEMPTS, attempts - feederCount);

        // Local fill keeps the storm dense the moment the camera enters it.
        for (int i = 0; i < localCount; i++) {
            double angle = FULL_TURN * (i + random.nextDouble()) / localCount;
            double distance = LOCAL_MIN_DISTANCE + biasTowardsPlayer(radius, LOCAL_BIAS_EXPONENT);
            double targetX = camera.posX + Math.cos(angle) * distance;
            double targetZ = camera.posZ + Math.sin(angle) * distance;
            SpawnPoint source = sourcePoint(targetX, targetZ, wind, LOCAL_TRAVEL_TICKS);
            float nearFactor = 1.0f - (float) Math.min(1.0, distance / radius);
            spawnSurface(source.x, source.z, nearFactor);
        }

        // Upstream curtain: origins sit where a mote starts to reach the camera.
        for (int i = 0; i < feederCount; i++) {
            SpawnPoint p = feederPoint(camera, wind, radius, SURFACE_FEEDER_TICKS, i, feederCount);
            float nearFactor = FEEDER_NEAR_MIN + random.nextFloat() * FEEDER_NEAR_SPREAD;
            spawnSurface(p.x, p.z, nearFactor);
        }

        spawnGroundHaze(camera, radius, wind);
        spawnVeil(camera, radius, wind);
    }

    @Override
    public void reset() {
        hasLastPosition = false;
        hazePhase = 0;
        veilPhase = 0;
    }

    private int surfaceAttempts(WorldClient world, Entity camera, WindBasis wind) {
        int base = world.isThundering() ? settings.particleStormDensity() : settings.particleDensity();
        float strength = settings.alwaysRaining() ? FULL_RAIN : world.getRainStrength(FULL_RAIN);
        int attempts = (int) (base * strength * SURFACE_ATTEMPT_SHARE);
        attempts = Math.min(MAX_SURFACE_ATTEMPTS, Math.max(MIN_SURFACE_ATTEMPTS, attempts));

        double moveX = hasLastPosition ? camera.posX - lastX : 0.0;
        double moveZ = hasLastPosition ? camera.posZ - lastZ : 0.0;
        lastX = camera.posX;
        lastZ = camera.posZ;
        hasLastPosition = true;
        double againstWind = wind.speed > EPSILON
                ? Math.max(0.0, -(moveX * wind.dirX + moveZ * wind.dirZ)) : 0.0;
        int movementBoost = (int) Math.ceil(againstWind * MOVEMENT_BOOST_PER_BLOCK);
        return Math.min(MAX_SURFACE_ATTEMPTS, attempts + movementBoost);
    }

    private void spawnSurface(double x, double z, float nearFactor) {
        int ix = (int) Math.floor(x);
        int iz = (int) Math.floor(z);
        if (!isSandColumn(x, z) || !sink.canSpawn(ParticleKind.SAND)) return;

        double y = view.surface(ix, iz) + random.nextDouble() * SURFACE_HEIGHT_SPREAD;
        float sandChance = (settings.sand().density() / PERCENT)
                * (SAND_CHANCE_BASE + nearFactor * SAND_CHANCE_NEAR_GAIN);
        if (settings.doSandParticles() && random.nextFloat() < sandChance) {
            sink.add(new DesertDustMoteFX(env,
                    x + random.nextDouble(), y, z + random.nextDouble()));

            float bigDustChance = BIG_DUST_CHANCE_BASE + nearFactor * BIG_DUST_CHANCE_NEAR_GAIN;
            if (random.nextFloat() < bigDustChance) {
                sink.add(new DustFX(env,
                        x + random.nextDouble(),
                        y + random.nextDouble() * BIG_DUST_HEIGHT_SPREAD,
                        z + random.nextDouble()));
            }
        }

        if (settings.doShrubParticles() && nearFactor < SHRUB_MAX_NEAR_FACTOR
                && random.nextFloat() < settings.shrub().density() / PERCENT) {
            sink.add(new ShrubFX(env, x + BLOCK_CENTER, y, z + BLOCK_CENTER));
        }
    }

    private void spawnGroundHaze(Entity camera, float radius, WindBasis wind) {
        if (!settings.doGroundFogParticles()) return;

        for (int i = 0; i < SURFACE_HAZE_PER_TICK; i++) {
            SpawnPoint p;
            boolean feeder = (i & 1) == 0;
            if (feeder) {
                p = feederPoint(camera, wind, radius * HAZE_RADIUS_SHARE, HAZE_FEEDER_TICKS,
                        hazePhase + i, SURFACE_HAZE_PER_TICK);
            } else {
                double angle = FULL_TURN * (hazePhase + i + random.nextDouble() * HAZE_PHASE_JITTER)
                        / SURFACE_HAZE_PER_TICK;
                double distance = HAZE_MIN_DISTANCE
                        + biasTowardsPlayer(radius * HAZE_LOCAL_RADIUS_SHARE, HAZE_BIAS_EXPONENT);
                p = new SpawnPoint(camera.posX + Math.cos(angle) * distance,
                        camera.posZ + Math.sin(angle) * distance);
            }

            int ix = (int) Math.floor(p.x);
            int iz = (int) Math.floor(p.z);
            if (!isSandColumn(p.x, p.z) || !sink.canSpawn(ParticleKind.FOG)) continue;

            sink.add(new DesertGroundFogFX(env,
                    p.x + centeredJitter(HAZE_SPREAD),
                    view.surface(ix, iz) + HAZE_SURFACE_OFFSET,
                    p.z + centeredJitter(HAZE_SPREAD)));
        }
        hazePhase = (hazePhase + 1) % SURFACE_HAZE_PER_TICK;
    }

    private void spawnVeil(Entity camera, float radius, WindBasis wind) {
        int feeder = Math.max(1, VEIL_PER_TICK - VEIL_LOCAL_PER_TICK);

        for (int i = 0; i < VEIL_LOCAL_PER_TICK; i++) {
            double angle = FULL_TURN * (veilPhase + i + random.nextDouble() * VEIL_PHASE_JITTER)
                    / VEIL_LOCAL_PER_TICK;
            double localRadius = Math.min(VEIL_MAX_LOCAL_RADIUS, radius * VEIL_LOCAL_RADIUS_SHARE);
            double distance = VEIL_MIN_DISTANCE + biasTowardsPlayer(localRadius, VEIL_BIAS_EXPONENT);
            double x = camera.posX + Math.cos(angle) * distance;
            double z = camera.posZ + Math.sin(angle) * distance;
            if (!isDesertAir(x, z) || !sink.canSpawn(ParticleKind.SAND)) continue;
            spawnVeilLayer(x, z, VEIL_LOCAL_HEIGHT);
        }

        // Layers may start beyond the particle radius and drift through the camera.
        for (int i = 0; i < feeder; i++) {
            SpawnPoint p = feederPoint(camera, wind, radius, VEIL_FEEDER_TICKS, veilPhase + i, feeder);
            if (!isDesertAir(p.x, p.z) || !sink.canSpawn(ParticleKind.SAND)) continue;
            spawnVeilLayer(p.x, p.z, VEIL_FEEDER_HEIGHT);
        }
        veilPhase = (veilPhase + 1) % VEIL_PER_TICK;
    }

    /** One veil sprite inside the ground layer; skipped while the column is unknown. */
    private void spawnVeilLayer(double x, double z, double layerHeight) {
        int surface = view.surface((int) Math.floor(x), (int) Math.floor(z));
        if (surface == WorldView.UNKNOWN_SURFACE) return;
        double y = surface + VEIL_GROUND_LIFT + random.nextDouble() * layerHeight;
        sink.add(new SandstormVeilFX(env, x, y, z));
    }

    /** Veil hangs in the air: the biome matters, not the block under it. Blended at borders. */
    private boolean isDesertAir(double x, double z) {
        blend.next();
        return traits.isDesert(view.biome(blend.x(x), blend.z(z)));
    }

    /** Sand weather at the column, blended at biome borders. */
    private boolean isSandColumn(double x, double z) {
        blend.next();
        return view.precipitation(blend.x(x), blend.z(z)) == PrecipitationType.SAND;
    }

    /** Back-traces a camera-space sample against the wind by {@code expectedTicks} of travel. */
    private SpawnPoint feederPoint(Entity camera, WindBasis wind, double radius,
            double expectedTicks, int index, int count) {
        double phase = (index + random.nextDouble()) / count;
        double lateral = centeredJitter(2.0 * radius * FEEDER_LATERAL_SHARE);

        // A minimum corridor length keeps the curtain from collapsing into a
        // ring when the wind is nearly still.
        double travel = Math.max(radius * FEEDER_MIN_TRAVEL_SHARE, wind.speed * expectedTicks
                * (FEEDER_TRAVEL_MIN + random.nextDouble() * FEEDER_TRAVEL_SPREAD));
        double upstream = radius * FEEDER_UPSTREAM_OFFSET_SHARE
                + travel * (FEEDER_UPSTREAM_MIN + phase * FEEDER_UPSTREAM_PHASE_GAIN);
        double along = -upstream + centeredJitter(radius * FEEDER_ALONG_JITTER_SHARE);

        return new SpawnPoint(camera.posX + wind.dirX * along + wind.sideX * lateral,
                camera.posZ + wind.dirZ * along + wind.sideZ * lateral);
    }

    /** Places a local sample upstream so that it drifts into the target area. */
    private SpawnPoint sourcePoint(double targetX, double targetZ, WindBasis wind, double expectedTicks) {
        double travel = wind.speed * expectedTicks
                * (SOURCE_TRAVEL_MIN + random.nextDouble() * SOURCE_TRAVEL_SPREAD);
        return new SpawnPoint(targetX - wind.dirX * travel, targetZ - wind.dirZ * travel);
    }

    private WindBasis windBasis(Entity camera) {
        WindVector w = env.wind().sample(camera.posX, camera.posZ,
                (float) (settings.sand().windStrength() * settings.sand().windMultiplier()));
        double speed = w.length();
        if (speed < EPSILON) return WindBasis.STILL;
        return new WindBasis(w.x() / speed, w.z() / speed, speed);
    }

    private double biasTowardsPlayer(double radius, double exponent) {
        return Math.pow(random.nextDouble(), exponent) * radius;
    }

    /** Uniform value in {@code [-width/2, width/2)}. */
    private double centeredJitter(double width) {
        return (random.nextDouble() - 0.5) * width;
    }

    private static final class SpawnPoint {
        final double x;
        final double z;

        SpawnPoint(double x, double z) {
            this.x = x;
            this.z = z;
        }
    }

    /** Unit wind direction, its left-hand perpendicular, and speed. */
    private static final class WindBasis {
        static final WindBasis STILL = new WindBasis(1.0, 0.0, 0.0);

        final double dirX;
        final double dirZ;
        final double sideX;
        final double sideZ;
        final double speed;

        WindBasis(double dirX, double dirZ, double speed) {
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.sideX = -dirZ;
            this.sideZ = dirX;
            this.speed = speed;
        }
    }
}
