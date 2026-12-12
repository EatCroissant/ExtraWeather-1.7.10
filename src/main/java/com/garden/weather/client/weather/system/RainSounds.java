package com.garden.weather.client.weather.system;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.weather.glass.GlassWeather;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.BiomeTraits;
import com.garden.weather.client.world.climate.ClimateBlend;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.sound.PlaySoundEvent17;

import java.util.Random;

/**
 * Rain, snow and sandstorm sounds from surfaces near the camera, like the
 * sound part of vanilla {@code addRainParticles}, but with a sound per
 * precipitation type. Surfaces come from the snapshot, not from the world.
 */
@SideOnly(Side.CLIENT)
public final class RainSounds implements WeatherSubsystem {

    private static final String RAIN_SOUND = "particlerain:weather.rain";
    private static final String RAIN_SOUND_ABOVE = "particlerain:weather.rain.above";
    private static final String RAIN_ON_GLASS = "particlerain:weather.rain.glass";
    private static final ResourceLocation GLASS_LOCATION = new ResourceLocation(RAIN_ON_GLASS);
    private static final String SNOW_SOUND = "particlerain:weather.snow";
    private static final String SNOW_SOUND_ABOVE = "particlerain:weather.snow.above";
    private static final String SAND_SOUND = "particlerain:weather.sandstorm";
    private static final String SAND_SOUND_ABOVE = "particlerain:weather.sandstorm.above";

    /** Probes per tick at full rain strength; scales with strength squared (vanilla). */
    private static final float MAX_PROBES = 100.0f;
    /** Horizontal and vertical probe distance from the camera. */
    private static final int PROBE_RADIUS = 10;
    private static final int SAMPLE_INTERVAL = 8;
    /** Ticks an ambient sample may run before a fresh probe replaces it. */
    private static final int AMBIENT_LIFETIME = 220;
    private static final float MIN_STRENGTH = 0.06f;
    private static final int MIN_PROBES = 4;
    /** Surface this far above the camera plays the muffled "above" variant. */
    private static final double ABOVE_OFFSET = 1.0;
    private static final double SURFACE_LIFT = 0.05;
    private static final float GLASS_VOLUME = 0.22f;
    private static final float GROUND_VOLUME = 0.38f;
    private static final float ABOVE_VOLUME = 0.24f;
    private static final float ABOVE_PITCH = 0.88f;
    private static final float NORMAL_PITCH = 1f;

    private static final String THUNDER = "weather.thunder";
    private static final String IMPACT = "weather.lightning.impact";
    private static final String VANILLA_THUNDER = "ambient.weather.thunder";
    private static final String VANILLA_EXPLODE = "random.explode";
    /** Vanilla bolt explosion: volume 2, pitch 0.5..0.7. */
    private static final float VANILLA_IMPACT_VOLUME = 2f;
    private static final float VANILLA_IMPACT_MAX_PITCH = 0.7f;
    private static final int IMPACT_MATCH_TICKS = 2;
    /**
     * 1.7.10 attenuation is linear over {@code 16 * volume} blocks. Bolts closer
     * than this play at the bolt itself; farther ones would fall silent, so they
     * are anchored next to the camera in the bolt's direction.
     */
    private static final double THUNDER_NEAR_RANGE = 80.0;
    private static final double ATTENUATION_BLOCKS = 16.0;
    private static final float THUNDER_NEAR_VOLUME = (float) (THUNDER_NEAR_RANGE / ATTENUATION_BLOCKS);
    private static final double THUNDER_ANCHOR_DISTANCE = 8.0;
    /** Loudness of a bolt just past the near range; falls with distance down to the floor. */
    private static final float THUNDER_EDGE_LOUDNESS = 0.6f;
    private static final float THUNDER_MIN_LOUDNESS = 0.15f;
    private static final float THUNDER_MAX_LOUDNESS = 0.95f;
    /** Loudness at which a sound of volume 1 at the anchor distance switches to range growth. */
    private static final float LOUDNESS_KNEE = 0.5f;
    private static final float IMPACT_VOLUME = 4f;

    private final WorldView view;
    private final BiomeTraits traits;
    private final WeatherSettings settings;
    private final GlassWeather glass;
    private final Random random = new Random();
    private final ClimateBlend blend = new ClimateBlend(random);
    /** Column whose climate chose the playing sound; blended, so not always under it. */
    private int ambientClimateX, ambientClimateZ;
    private final Minecraft mc = Minecraft.getMinecraft();
    private ISound ambient;
    private PrecipitationType ambientType;
    private long nextSample, ambientEnd, lastThunderTick = Long.MIN_VALUE;
    private ISound lastThunder;

    public RainSounds(WorldView view, BiomeTraits traits, WeatherSettings settings, GlassWeather glass) {
        this.view = view;
        this.traits = traits;
        this.settings = settings;
        this.glass = glass;
    }

    @Override
    public String name() {
        return "rainSounds";
    }

    @Override
    public void tick(TickContext ctx) {
        WorldClient world = ctx.world();
        float strength = settings.alwaysRaining() ? 1f : world.getRainStrength(1f);
        if (strength < MIN_STRENGTH || settings.renderVanillaWeather() || settings.tickVanillaWeather()) {
            stopAmbient();
            return;
        }
        if (ctx.tick() < nextSample) return;
        nextSample = ctx.tick() + SAMPLE_INTERVAL;
        Entity camera = ctx.view();
        if (ambient != null) {
            double distance = camera.getDistanceSq(ambient.getXPosF(), ambient.getYPosF(), ambient.getZPosF());
            if (ctx.tick() >= ambientEnd || distance > PROBE_RADIUS * PROBE_RADIUS || !enabled(ambientType)
                    || changedClimate()) {
                stopAmbient();
            } else if (mc.getSoundHandler().isSoundPlaying(ambient)) {
                return;
            }
        }

        Vec3 contact = settings.doRainSounds() ? glass.rainContact(camera) : null;
        if (contact != null) {
            startAmbient(ctx, PrecipitationType.RAIN, RAIN_ON_GLASS, strength * GLASS_VOLUME, NORMAL_PITCH,
                    contact.xCoord, contact.yCoord, contact.zCoord);
            return;
        }

        int cameraX = MathHelper.floor_double(camera.posX);
        int cameraZ = MathHelper.floor_double(camera.posZ);
        int probes = Math.max(MIN_PROBES, (int) (MAX_PROBES * strength * strength));
        double nearest = PROBE_RADIUS * PROBE_RADIUS;
        PrecipitationType type = PrecipitationType.NONE;
        int foundX = 0, foundY = 0, foundZ = 0, climateX = 0, climateZ = 0;
        for (int i = 0; i < probes; i++) {
            int x = cameraX + random.nextInt(2 * PROBE_RADIUS + 1) - PROBE_RADIUS;
            int z = cameraZ + random.nextInt(2 * PROBE_RADIUS + 1) - PROBE_RADIUS;
            int y = view.surface(x, z);
            if (y == WorldView.UNKNOWN_SURFACE) continue;
            double distance = camera.getDistanceSq(x + 0.5, y + SURFACE_LIFT, z + 0.5);
            if (distance >= nearest) continue;
            blend.next();
            int blendX = blend.x(x + 0.5), blendZ = blend.z(z + 0.5);
            PrecipitationType candidate = columnType(blendX, blendZ);
            if (!enabled(candidate)) continue;
            climateX = blendX;
            climateZ = blendZ;
            nearest = distance;
            type = candidate;
            foundX = x;
            foundY = y;
            foundZ = z;
        }
        if (type == PrecipitationType.NONE) return;
        ambientClimateX = climateX;
        ambientClimateZ = climateZ;
        boolean above = foundY > camera.posY + ABOVE_OFFSET;
        startAmbient(ctx, type, soundFor(type, above), strength * (above ? ABOVE_VOLUME : GROUND_VOLUME),
                above ? ABOVE_PITCH : NORMAL_PITCH, foundX + 0.5, foundY + SURFACE_LIFT, foundZ + 0.5);
    }

    @Override
    public void reset() {
        stopAmbient();
        nextSample = 0;
        lastThunder = null;
        lastThunderTick = Long.MIN_VALUE;
    }

    private void startAmbient(TickContext ctx, PrecipitationType type, String sound,
            float volume, float pitch, double x, double y, double z) {
        ambient = new PositionedSoundRecord(new ResourceLocation(sound), volume, pitch, (float) x, (float) y, (float) z);
        ambientType = type;
        ambientEnd = ctx.tick() + AMBIENT_LIFETIME;
        mc.getSoundHandler().playSound(ambient);
    }

    private void stopAmbient() {
        if (ambient == null) return;
        mc.getSoundHandler().stopSound(ambient);
        ambient = null;
    }

    private boolean changedClimate() {
        if (ambient.getPositionedSoundLocation().equals(GLASS_LOCATION)) return false;
        return columnType(ambientClimateX, ambientClimateZ) != ambientType;
    }

    private PrecipitationType columnType(int x, int z) {
        PrecipitationType type = view.precipitation(x, z);
        return type == PrecipitationType.NONE && traits.isDesert(view.biome(x, z)) ? PrecipitationType.SAND : type;
    }

    private boolean enabled(PrecipitationType type) {
        switch (type) {
            case RAIN: return settings.doRainSounds();
            case SNOW: return settings.doSnowSounds();
            case SAND: return settings.doSandSounds();
            default: return false;
        }
    }

    private static String soundFor(PrecipitationType type, boolean above) {
        switch (type) {
            case RAIN:
                return above ? RAIN_SOUND_ABOVE : RAIN_SOUND;
            case SNOW:
                return above ? SNOW_SOUND_ABOVE : SNOW_SOUND;
            case SAND:
                return above ? SAND_SOUND_ABOVE : SAND_SOUND;
            default:
                throw new IllegalArgumentException("Expected a precipitation sound for " + type);
        }
    }

    /**
     * Replaces the vanilla bolt sounds. Vanilla plays thunder at volume 10000 so
     * it is heard everywhere; the replacement keeps that reach by anchoring
     * distant bolts near the camera instead of letting attenuation mute them.
     */
    @SubscribeEvent
    public void onLightningSound(PlaySoundEvent17 event) {
        WorldClient world = mc.theWorld;
        Entity camera = mc.renderViewEntity;
        if (world == null || camera == null || event.result != event.sound
                || !"minecraft".equals(event.sound.getPositionedSoundLocation().getResourceDomain())) return;
        ISound source = event.sound;
        long tick = world.getTotalWorldTime();
        if (VANILLA_THUNDER.equals(event.name)) {
            lastThunder = source;
            lastThunderTick = tick;
            event.result = thunder(source, camera);
        } else if (VANILLA_EXPLODE.equals(event.name) && lastThunder != null
                && tick - lastThunderTick <= IMPACT_MATCH_TICKS && samePosition(source, lastThunder)
                && source.getVolume() == VANILLA_IMPACT_VOLUME && source.getPitch() < VANILLA_IMPACT_MAX_PITCH) {
            event.result = sound(IMPACT, IMPACT_VOLUME, source.getXPosF(), source.getYPosF(), source.getZPosF());
            lastThunder = null;
        }
    }

    private static ISound thunder(ISound bolt, Entity camera) {
        double dx = bolt.getXPosF() - camera.posX;
        double dy = bolt.getYPosF() - camera.posY;
        double dz = bolt.getZPosF() - camera.posZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= THUNDER_NEAR_RANGE) {
            return sound(THUNDER, THUNDER_NEAR_VOLUME, bolt.getXPosF(), bolt.getYPosF(), bolt.getZPosF());
        }
        float loudness = MathHelper.clamp_float((float) (THUNDER_EDGE_LOUDNESS * THUNDER_NEAR_RANGE / distance),
                THUNDER_MIN_LOUDNESS, THUNDER_MAX_LOUDNESS);
        double scale = THUNDER_ANCHOR_DISTANCE / distance;
        return sound(THUNDER, volumeFor(loudness), (float) (camera.posX + dx * scale),
                (float) (camera.posY + dy * scale), (float) (camera.posZ + dz * scale));
    }

    /**
     * Volume that yields the given gain at {@link #THUNDER_ANCHOR_DISTANCE}
     * under 1.7.10 linear attenuation: below volume 1 the range stays 16 blocks
     * and the volume scales the gain, above it the range grows with the volume.
     */
    private static float volumeFor(float loudness) {
        float edge = (float) (THUNDER_ANCHOR_DISTANCE / ATTENUATION_BLOCKS);
        if (loudness <= LOUDNESS_KNEE) return loudness / (1f - edge);
        return edge / (1f - loudness);
    }

    private static boolean samePosition(ISound a, ISound b) {
        return a.getXPosF() == b.getXPosF() && a.getYPosF() == b.getYPosF() && a.getZPosF() == b.getZPosF();
    }

    private static ISound sound(String name, float volume, float x, float y, float z) {
        return new PositionedSoundRecord(new ResourceLocation("particlerain", name), volume, NORMAL_PITCH, x, y, z);
    }
}
