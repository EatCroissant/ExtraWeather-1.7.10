package com.garden.weather.client.weather.spawn;

import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.weather.WindDrivenRain;
import com.garden.weather.client.wind.WindField;
import com.garden.weather.client.wind.WindVector;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.BiomeTraits;
import com.garden.weather.client.world.climate.ClimateBlend;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.ParticleEnvironment;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * Picks spawn columns around the camera and hands each to the emitter of its
 * climate. Reads the world only through {@link WorldView}.
 *
 * Samples are uniform in the disc of {@code particleRadius}; columns without
 * weather reject theirs, so the rate scales with the share of the disc that
 * has weather. The climate is read through {@link ClimateBlend}, so near a
 * biome border rain, snow and sand mix instead of meeting at a line.
 */
@SideOnly(Side.CLIENT)
public final class PrecipitationSampler implements WeatherSubsystem {

    /** Vertical spawn band around the camera. */
    private static final double BAND_BELOW = 4.0;
    private static final double BAND_ABOVE = 12.0;
    /** Particles start this far above the column surface, never inside it. */
    private static final double SURFACE_CLEARANCE = 0.5;
    private static final double SHELTERED_RAIN_CHANCE = 0.18;
    /** Extra samples per block moved in a tick, so running does not outpace the weather. */
    private static final double MOVEMENT_BOOST_PER_BLOCK = 4.0;
    private static final int MIN_FORCED_DENSITY = 1;
    private static final float CURRENT_FRAME = 1.0f;

    /** Wind lead keeps particles this far inside the radius. */
    private static final double WIND_LEAD_MARGIN = 2.0;
    private static final double COMPENSATED_EDGE_MARGIN = 1.0;
    private static final double MIN_FALL_TICKS = 1.0;
    private static final double EPSILON = 1.0e-4;
    private static final double FULL_TURN = Math.PI * 2.0;

    private final WorldView view;
    private final WeatherSettings settings;
    private final ClientCamera clientCamera;
    private final WindField wind;
    private final WindVector windSample = new WindVector();
    private final BiomeTraits traits;
    private final SpawnRandom random;
    private final CloudMist mist;
    private final Map<PrecipitationType, ColumnEmitter> emitters =
            new EnumMap<PrecipitationType, ColumnEmitter>(PrecipitationType.class);
    private final Map<PrecipitationType, Boolean> active =
            new EnumMap<PrecipitationType, Boolean>(PrecipitationType.class);
    private final SpawnColumn column = new SpawnColumn();
    private final ClimateBlend blend = new ClimateBlend(new Random());

    /** Output of {@link #leadAgainstWind}. */
    private double leadX;
    private double leadZ;
    private double carriedAttempts;
    private boolean hasLastPosition;
    private double lastX;
    private double lastZ;

    public PrecipitationSampler(ParticleEnvironment env, BiomeTraits traits) {
        this.view = env.view();
        this.settings = env.settings();
        this.clientCamera = env.camera();
        this.wind = env.wind();
        this.traits = traits;
        this.random = new SpawnRandom();
        this.mist = new CloudMist(env, random);
        register(new RainEmitter(env, random, mist));
        register(new SnowEmitter(env, random, mist));
        register(new OpenSandEmitter(env, random));
    }

    private void register(ColumnEmitter emitter) {
        emitters.put(emitter.type(), emitter);
    }

    @Override
    public String name() {
        return "precipitation";
    }

    @Override
    public void tick(TickContext ctx) {
        WorldClient world = ctx.world();
        Entity camera = ctx.view();
        double moved = trackMovement(camera);
        if (!world.isRaining() && !settings.alwaysRaining()) return;
        mist.beginTick(ctx);
        for (ColumnEmitter emitter : emitters.values()) active.put(emitter.type(), emitter.isActive(ctx));

        int density = density(world);
        double attempts = density + Math.min(density, Math.ceil(moved * MOVEMENT_BOOST_PER_BLOCK)) + carriedAttempts;
        int count = (int) attempts;
        carriedAttempts = attempts - count;
        double radius = settings.particleRadius();
        boolean storm = world.isThundering();
        for (int i = 0; i < count; i++) {
            // Uniform point in the disc, inside its block: integer offsets
            // lined drops up in a grid visible along the axes.
            double distance = radius * Math.sqrt(random.nextDouble());
            double angle = random.nextDouble() * FULL_TURN;
            sample(world, camera, camera.posX + Math.cos(angle) * distance, camera.posZ + Math.sin(angle) * distance, storm);
        }
    }

    @Override
    public void reset() {
        hasLastPosition = false;
        carriedAttempts = 0.0;
    }

    private double trackMovement(Entity camera) {
        double moved = hasLastPosition ? Math.hypot(camera.posX - lastX, camera.posZ - lastZ) : 0.0;
        lastX = camera.posX;
        lastZ = camera.posZ;
        hasLastPosition = true;
        return moved;
    }

    private int density(WorldClient world) {
        int base = world.isThundering() ? settings.particleStormDensity() : settings.particleDensity();
        return settings.alwaysRaining()
                ? Math.max(MIN_FORCED_DENSITY, base)
                : Math.max(0, Math.round(base * world.getRainStrength(CURRENT_FRAME)));
    }

    private void sample(WorldClient world, Entity camera, double x, double z, boolean storm) {
        blend.next();
        PrecipitationType type = view.precipitation(blend.x(x), blend.z(z));
        ColumnEmitter emitter = emitters.get(type);
        if (emitter == null || !active.get(type)) return;

        // A band around the camera, not "terrain + 2": that made a visible
        // wall over mountains.
        double bottom = camera.posY - BAND_BELOW;
        double top = camera.posY + BAND_ABOVE;
        if (emitter.startsAboveSurface()) {
            int columnX = floor(x), columnZ = floor(z);
            int surface = view.surface(columnX, columnZ);
            if (type == PrecipitationType.RAIN && settings.doRainParticles() && surface > bottom
                    && random.nextDouble() < SHELTERED_RAIN_CHANCE
                    && emitShelteredRain(world, emitter, x, z, bottom, top, surface, storm)) return;
            bottom = Math.max(bottom, surface + SURFACE_CLEARANCE);
            if (bottom >= top) return;
        }
        double y = bottom + random.nextDouble() * (top - bottom);
        if (!settings.spawnAboveClouds() && y > settings.cloudHeight()) y = settings.cloudHeight();

        leadAgainstWind(emitter, x, y, z, storm);
        int columnX = floor(leadX);
        int columnZ = floor(leadZ);
        // Wind lead must not carry a particle into another climate, under a
        // roof or into a hill. The blend offset travels with the sample.
        if (view.precipitation(blend.x(leadX), blend.z(leadZ)) != type) return;
        int surface = view.surface(columnX, columnZ);
        if (emitter.startsAboveSurface() && y < surface) return;

        column.set(leadX, y, leadZ, columnX, columnZ, surface, traits.humidity(view.biome(columnX, columnZ)));
        emitter.emit(column);
    }

    private boolean emitShelteredRain(WorldClient world, ColumnEmitter emitter, double x, double z,
            double bottom, double top, int surface, boolean storm) {
        double limit = Math.min(surface - SURFACE_CLEARANCE, top);
        if (!settings.spawnAboveClouds()) limit = Math.min(limit, settings.cloudHeight());
        if (limit <= bottom) return false;
        double y = bottom + random.nextDouble() * (limit - bottom);
        WindVector drift = wind.sample(x, z, emitter.windStrength(storm), windSample);
        if (settings.yLevelWindAdjustment()) drift.scale(WindField.heightFactor(y));
        double fallSpeed = emitter.fallSpeed();
        if (!WindDrivenRain.reachesSky(world, view, x, y, z, drift.x() / fallSpeed, drift.z() / fallSpeed)) return false;

        int columnX = floor(x), columnZ = floor(z);
        column.set(x, y, z, columnX, columnZ, surface, traits.humidity(view.biome(columnX, columnZ)));
        emitter.emit(column);
        return true;
    }

    /**
     * Moves the sample upwind so that the particle lands where it was
     * sampled; the result goes to {@link #leadX}/{@link #leadZ}, no array
     * per sample.
     */
    private void leadAgainstWind(ColumnEmitter emitter, double x, double y, double z, boolean storm) {
        leadX = x;
        leadZ = z;
        if (wind.spawnCompensation() <= 0.0f) return;
        double fallDistance = Math.max(0.0, y - view.surface(floor(x), floor(z)));
        double fallTime = Math.max(MIN_FALL_TICKS, fallDistance / emitter.fallSpeed());
        WindVector drift = wind.sample(x, z, emitter.windStrength(storm), windSample);
        if (settings.yLevelWindAdjustment()) drift.scale(WindField.heightFactor(y));
        double speed = drift.length();
        double lead = Math.min(settings.particleRadius() - WIND_LEAD_MARGIN,
                Math.max(0.0, speed * fallTime * wind.spawnCompensation()));
        if (speed > EPSILON && lead > 0.0) {
            x -= drift.x() / speed * lead;
            z -= drift.z() / speed * lead;
        }
        double dx = x - clientCamera.x();
        double dz = z - clientCamera.z();
        double distance = Math.hypot(dx, dz);
        double maxDistance = settings.particleRadius() - COMPENSATED_EDGE_MARGIN;
        if (distance > maxDistance && distance > EPSILON) {
            x = clientCamera.x() + dx / distance * maxDistance;
            z = clientCamera.z() + dz / distance * maxDistance;
        }
        leadX = x;
        leadZ = z;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}
