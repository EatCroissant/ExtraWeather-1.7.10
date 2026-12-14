package com.garden.weather.particle;

import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.Sprite;
import com.garden.weather.particle.render.TextureLayer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.world.biome.BiomeGenBase;

import java.util.Locale;

/**
 * Weather particle: plain data plus behaviour, no {@code EntityFX}.
 * An entity allocated a DataWatcher, a bounding box and its own Random per
 * raindrop; a particle is a few fields.
 *
 * Lifecycle: created by an emitter, handed to a {@link ParticleSink}, then
 * {@link #update()} once per tick and {@link #render} once per frame until
 * {@link #kill()}. The world is read once per tick through the
 * {@link ParticleEnvironment}; rendering never touches the world.
 */
@SideOnly(Side.CLIENT)
public abstract class Particle {

    /** Alpha lost per tick while fading out. */
    private static final float FADE_OUT_PER_TICK = 0.05f;
    private static final int DEFAULT_FADE_IN_TICKS = 20;
    private static final float FULL_ALPHA = 1.0f;
    /** Biome temperature is compared every this many ticks. */
    private static final int BIOME_CHECK_INTERVAL = 10;
    /** A particle that drifted into a biome this much warmer or colder fades out. */
    private static final float BIOME_TEMPERATURE_TOLERANCE = 0.4f;
    /** Light is sampled slightly above the particle centre. */
    private static final double LIGHT_PROBE_LIFT = 0.1;
    /**
     * Light is read again at least this often even inside one block. Two
     * world lookups per particle per tick were the largest per-particle cost;
     * slow snow and fog stay in one block for many ticks.
     */
    private static final int LIGHT_REFRESH_TICKS = 10;
    private static final int NO_LIGHT_BLOCK = Integer.MIN_VALUE;
    /** Below this alpha nothing is drawn. */
    protected static final float MIN_VISIBLE_ALPHA = 0.004f;
    /** Fading particles further than the radius plus this margin are removed at once. */
    private static final double CULL_MARGIN = 4.0;
    /** Soft edge of the weather cylinder: fading starts at this share of the radius. */
    private static final float EDGE_FADE_START = 0.7f;
    private static final float MIN_EDGE_RADIUS = 4.0f;
    private static final float NEUTRAL = 1.0f;
    private static final String PATH_NUMBER_FORMAT = "%.2f";

    protected final ParticleEnvironment env;
    /** Shortcuts into the environment, read by nearly every update. */
    protected final WeatherSettings settings;
    protected final ParticleReach reach;
    protected final ClientCamera camera;

    protected double x, y, z;
    protected double prevX, prevY, prevZ;
    protected double motionX, motionY, motionZ;
    protected int age;
    protected int maxAge;
    protected float scale;
    protected float red = NEUTRAL, green = NEUTRAL, blue = NEUTRAL;
    protected float alpha;
    protected float targetAlpha = FULL_ALPHA;
    /** Ticks to reach targetAlpha. Fast particles (rain) need a short fade-in. */
    protected int fadeInTicks = DEFAULT_FADE_IN_TICKS;
    protected boolean fadingOut;
    protected Sprite sprite;

    private final float spawnTemperature;
    private int lightmap = ParticleEnvironment.OPEN_SKY_LIGHTMAP;
    private int lightAge = -1;
    private int lightBlockX = NO_LIGHT_BLOCK;
    private int lightBlockY;
    private int lightBlockZ;
    private boolean dead;

    // Path trace for the debug database.
    private int id;
    private final long spawnTick;
    private final double spawnCameraX, spawnCameraZ;
    private final double startX, startY, startZ;

    protected Particle(ParticleEnvironment env, double x, double y, double z, float scale) {
        this.env = env;
        this.settings = env.settings();
        this.reach = env.reach();
        this.camera = env.camera();
        this.x = this.prevX = this.startX = x;
        this.y = this.prevY = this.startY = y;
        this.z = this.prevZ = this.startZ = z;
        this.scale = scale;
        this.spawnTick = env.tick();
        this.spawnCameraX = camera.x();
        this.spawnCameraZ = camera.z();
        this.spawnTemperature = temperatureHere();
        sampleLight();
    }

    // --- identity -------------------------------------------------------------

    public ParticleKind kind() {
        return ParticleKind.OTHER;
    }

    public TextureLayer textureLayer() {
        return TextureLayer.WEATHER_ATLAS;
    }

    public final boolean isDead() {
        return dead;
    }

    public final void kill() {
        dead = true;
    }

    public final double x() {
        return x;
    }

    public final double z() {
        return z;
    }

    public final int age() {
        return age;
    }

    /** Called by the particle system when the particle enters it. */
    public final void assignId(int id) {
        this.id = id;
    }

    // --- simulation -----------------------------------------------------------

    /** One tick: age, fade, move, range and biome checks, light. */
    public void update() {
        if (!beginTick()) return;
        if (!updateFade()) return;
        x += motionX;
        y += motionY;
        z += motionZ;
        if (age % BIOME_CHECK_INTERVAL == 0 && fadesOnBiomeChange() && leftSpawnClimate()) {
            fadingOut = true;
        }
        if (age % BIOME_CHECK_INTERVAL == 0 && fadesUnderRoof() && underRoof()) {
            fadingOut = true;
        }
        checkRange();
        if (!dead && !samplesLightAtRender()) sampleLight();
    }

    /** Stores the previous position and ages the particle; false once it expired. */
    protected final boolean beginTick() {
        prevX = x;
        prevY = y;
        prevZ = z;
        if (age++ >= maxAge) {
            kill();
            return false;
        }
        return true;
    }

    /** Fade-in towards targetAlpha or fade-out; false once fully faded. */
    protected final boolean updateFade() {
        if (fadingOut) {
            alpha -= FADE_OUT_PER_TICK;
            if (alpha <= 0.0f) {
                kill();
                return false;
            }
        } else if (alpha < targetAlpha) {
            alpha = Math.min(targetAlpha, alpha + targetAlpha / Math.max(1, fadeInTicks));
        }
        return true;
    }

    protected boolean samplesLightAtRender() {
        return false;
    }

    protected final void sampleLight() {
        lightAt(x, y + LIGHT_PROBE_LIFT, z, LIGHT_REFRESH_TICKS);
    }

    protected final int lightAt(double px, double py, double pz, int refreshTicks) {
        int bx = floor(px);
        int by = floor(py);
        int bz = floor(pz);
        if (bx == lightBlockX && by == lightBlockY && bz == lightBlockZ
                && age - lightAge < refreshTicks) {
            return lightmap;
        }
        lightAge = age;
        lightBlockX = bx;
        lightBlockY = by;
        lightBlockZ = bz;
        lightmap = env.lightmap(bx, by, bz);
        return lightmap;
    }

    /** Weather can cross biome borders; only particles bound to their source biome fade. */
    protected boolean fadesOnBiomeChange() {
        return true;
    }

    /** Wind-borne dust carried under a roof (into a room, through glass) fades instead of hanging there. */
    protected boolean fadesUnderRoof() {
        return false;
    }

    private boolean underRoof() {
        int surface = env.view().surface(floor(x), floor(z));
        return surface != WorldView.UNKNOWN_SURFACE && y < surface;
    }

    /** Default range: horizontal distance to the camera beyond the emitter radius. */
    protected void checkRange() {
        if (horizontalDistanceSq() > square(reach.emitter())) {
            if (despawnsOutsideEmitter()) kill();
            else fadingOut = true;
        }
    }

    protected boolean despawnsOutsideEmitter() {
        return false;
    }

    /** Fast second-stage cleanup for particles already fading far away. */
    public final boolean shouldCullAfterFade() {
        if (!fadingOut) return false;
        double radius = (kind() == ParticleKind.SAND ? reach.sandTransport() : reach.emitter())
                + CULL_MARGIN;
        return horizontalDistanceSq() > square(radius);
    }

    /** Called once by the particle system after removal. */
    public final void onRemoved() {
        if (kind().isTraced() && env.traces().isEnabled()) {
            env.traces().record(id, getClass().getSimpleName(), spawnTick, env.tick(),
                    spawnCameraX, spawnCameraZ, startX, startY, startZ, x, y, z);
        }
    }

    /** Debug line: type, id, start, current position. */
    public final String describePath() {
        return getClass().getSimpleName() + " id=" + id
                + " start=(" + round(startX) + ',' + round(startY) + ',' + round(startZ) + ')'
                + " now=(" + round(x) + ',' + round(y) + ',' + round(z) + ')';
    }

    private boolean leftSpawnClimate() {
        float now = temperatureHere();
        return !Float.isNaN(now) && !Float.isNaN(spawnTemperature)
                && Math.abs(now - spawnTemperature) > BIOME_TEMPERATURE_TOLERANCE;
    }

    private float temperatureHere() {
        BiomeGenBase biome = env.view().biome(floor(x), floor(z));
        return biome == null ? Float.NaN : biome.getFloatTemperature(floor(x), floor(y), floor(z));
    }

    // --- rendering ------------------------------------------------------------

    public abstract void render(RenderFrame frame, QuadWriter quads);

    /**
     * Sets colour and light for the next quads: own colour x {@code shade},
     * alpha x {@code alphaFactor}; day, night and torch light come from the lightmap.
     * False when nothing would be visible.
     */
    protected final boolean beginQuad(QuadWriter quads, float shade, float alphaFactor) {
        float a = alpha * alphaFactor;
        if (sprite == null || a <= MIN_VISIBLE_ALPHA) return false;
        quads.color(red * shade, green * shade, blue * shade, a);
        quads.lightmap(lightmap);
        return true;
    }

    protected final boolean beginQuad(QuadWriter quads, float alphaFactor) {
        return beginQuad(quads, NEUTRAL, alphaFactor);
    }

    protected final double relX(RenderFrame frame) {
        return prevX + (x - prevX) * frame.partialTicks() - frame.cameraX();
    }

    protected final double relY(RenderFrame frame) {
        return prevY + (y - prevY) * frame.partialTicks() - frame.cameraY();
    }

    protected final double relZ(RenderFrame frame) {
        return prevZ + (z - prevZ) * frame.partialTicks() - frame.cameraZ();
    }

    protected final float cameraDistance(RenderFrame frame) {
        double dx = relX(frame), dy = relY(frame), dz = relZ(frame);
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** 0 at {@code near} blocks from the camera, 1 at {@code far} and beyond. */
    protected final float distanceFactor(RenderFrame frame, float near, float far) {
        if (far <= near) return NEUTRAL;
        return clamp01((cameraDistance(frame) - near) / (far - near));
    }

    /**
     * Soft fade near the emitter radius: hides the hard edge of the weather
     * cylinder, which is visible because fog is off in RenderWorldLast.
     */
    protected final float edgeFade(RenderFrame frame) {
        double dx = relX(frame), dz = relZ(frame);
        float radius = Math.max(MIN_EDGE_RADIUS, settings.particleRadius());
        float distance = (float) Math.sqrt(dx * dx + dz * dz);
        float t = clamp01((distance - radius * EDGE_FADE_START) / (radius * (1.0f - EDGE_FADE_START)));
        return 1.0f - smoothstep(t);
    }

    // --- helpers --------------------------------------------------------------

    public final void setColor(float red, float green, float blue) {
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    protected final double horizontalDistanceSq() {
        double dx = x - camera.x();
        double dz = z - camera.z();
        return dx * dx + dz * dz;
    }

    protected final double distanceSq() {
        double dy = y - camera.y();
        return horizontalDistanceSq() + dy * dy;
    }

    protected static double square(double value) {
        return value * value;
    }

    protected static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    protected static float lerp(float from, float to, float t) {
        return from + (to - from) * clamp01(t);
    }

    protected static int floor(double value) {
        return (int) Math.floor(value);
    }

    private static float smoothstep(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    private static String round(double value) {
        return String.format(Locale.ROOT, PATH_NUMBER_FORMAT, value);
    }
}
