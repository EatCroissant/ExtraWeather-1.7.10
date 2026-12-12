package com.garden.weather.client.render;

import com.garden.weather.ExtraWeather;
import com.garden.weather.particle.render.AtlasFrames;
import com.garden.weather.particle.render.SpriteSource;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Динамический атлас погодных частиц: исходные png собираются в один лист
 * в памяти и регистрируются как DynamicTexture. {@link #frame} отдаёт
 * uv-координаты кадра в формате [minU, minV, maxU, maxV].
 *
 * Built once on the main thread by {@link #build}; afterwards immutable and
 * readable from any thread.
 */
@SideOnly(Side.CLIENT)
public final class DynamicAtlas implements SpriteSource {
    public static final ResourceLocation LOCATION =
            new ResourceLocation(ExtraWeather.MODID, "textures/atlas/dynamic.png");

    private static final Logger LOG = LogManager.getLogger("ExtraWeather/Atlas");

    private static final int ATLAS_SIZE = 2048;
    // полутексель-отступ против «протекания» соседних кадров
    private static final float INSET = 0.5f / ATLAS_SIZE;

    private static final int ALPHA_SHIFT = 24;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int CHANNEL = 0xFF;
    private static final int MAX_CHANNEL = 255;
    private static final int RGB_MASK = 0x00FFFFFF;
    private static final int TRANSPARENT = 0x00000000;
    private static final int OPAQUE_WHITE = 0xFFFFFFFF;

    /** Dust texels darker or more transparent than this are dropped. */
    private static final int DUST_CUTOFF = 8;
    /** Pale neutral sand, not saturated yellow-orange. */
    private static final int DUST_RED = 0xDF, DUST_GREEN = 0xDC, DUST_BLUE = 0xC9;

    /** weather_snow.png: a vertical strip of square tiles. */
    private static final int SNOW_TILE = 16;

    private static final long STREAK_SEED = 0x5241494EL;
    /** Share of streak texels made fully transparent in a dithered variant. */
    private static final float STREAK_HOLE_CHANCE = 0.16f;
    private static final float STREAK_ALPHA_FLOOR = 0.62f;
    private static final float STREAK_ALPHA_SPREAD = 0.38f;

    private static final long RAIN_LINE_SEED = 0x4C494E45L;
    private static final int RAIN_LINE_WIDTH = 2;
    private static final int RAIN_LINE_HEIGHT = 32;
    /** Linear resampling samples texel centres. */
    private static final float TEXEL_CENTER = 0.5f;
    /** The lower share of the line is the head and gets brighter. */
    private static final float HEAD_START = 0.8f;
    private static final float HEAD_SHARE = 0.2f;
    private static final float HEAD_BOOST = 0.25f;
    private static final float TAIL_MIN = 0.55f;
    private static final float TAIL_SPREAD = 0.45f;
    /** Length of the tail's fade-in, in shares of the line. */
    private static final float TAIL_FADE = 0.25f;
    /** The last texels are the solid head. */
    private static final int SOLID_HEAD_TEXELS = 4;
    private static final float GRAIN_HOLE_CHANCE = 0.10f;
    private static final float GRAIN_HOLE_ALPHA = 0.35f;
    private static final float GRAIN_FLOOR = 0.75f;
    private static final float GRAIN_SPREAD = 0.25f;

    /** drop.png: four square frames in a strip or a 2x2 grid. */
    private static final int DROP_TILE = 4;
    private static final int DROP_GRID = 2;
    private static final int DROP_GRID_MASK = DROP_GRID - 1;

    private final Map<String, float[]> frames;

    private DynamicAtlas(Map<String, float[]> frames) {
        this.frames = Collections.unmodifiableMap(frames);
    }

    /**
     * Builds the sheet and uploads it as {@link #LOCATION}. A broken resource
     * pack yields an empty atlas: particles without a sprite are not drawn,
     * the game keeps running.
     */
    public static DynamicAtlas build(IResourceManager resources, TextureManager textures) {
        Builder builder = new Builder(resources);
        try {
            BufferedImage sheet = builder.pack();
            textures.loadTexture(LOCATION, new DynamicTexture(sheet));
            LOG.info("dynamic atlas built: {} frames", builder.frames.size());
            return new DynamicAtlas(builder.frames);
        } catch (Exception e) {
            LOG.error("failed to build dynamic atlas", e);
            return new DynamicAtlas(new HashMap<String, float[]>());
        }
    }

    /** uv кадра или null, если атлас не собрался. */
    @Override
    public float[] frame(String name) {
        return frames.get(name);
    }

    private static int alpha(int pixel) {
        return (pixel >>> ALPHA_SHIFT) & CHANNEL;
    }

    private static int gray(int pixel) {
        return pixel & CHANNEL;
    }

    private static int withAlpha(int rgb, int alpha) {
        return (Math.max(0, Math.min(MAX_CHANNEL, alpha)) << ALPHA_SHIFT) | (rgb & RGB_MASK);
    }

    /** Packing state of one build. */
    private static final class Builder {
        private final IResourceManager resources;
        private final Map<String, float[]> frames = new HashMap<String, float[]>();
        private Graphics2D g;
        private int cursorX;
        private int cursorY;
        private int rowHeight;

        Builder(IResourceManager resources) {
            this.resources = resources;
        }

        BufferedImage pack() throws Exception {
            BufferedImage atlas = new BufferedImage(ATLAS_SIZE, ATLAS_SIZE, BufferedImage.TYPE_INT_ARGB);
            g = atlas.createGraphics();
            try {
                put(AtlasFrames.DUST, normalizeDust(load("textures/particle/dust.png")));
                put(AtlasFrames.FOG, normalizeAlphaSprite(load("textures/particle/fog_dithered.png")));
                put(AtlasFrames.GROUND_FOG, normalizeAlphaSprite(load("textures/particle/ground_fog.png")));
                putRainFrames(load("textures/particle/streak.png"));
                putDropFrames();
                BufferedImage snow = load("textures/blocks/weather_snow.png");
                for (int i = 0; i < AtlasFrames.SNOW_FLAKES; i++) {
                    put(AtlasFrames.numbered(AtlasFrames.SNOW, i),
                            snow.getSubimage(0, i * SNOW_TILE, SNOW_TILE, SNOW_TILE));
                }
                for (int i = 0; i < AtlasFrames.RIPPLE_FRAMES; i++) {
                    put(AtlasFrames.numbered(AtlasFrames.RIPPLE, i),
                            load("textures/blocks/weather_ripple" + i + ".png"));
                }
            } finally {
                g.dispose();
            }
            return atlas;
        }

        private BufferedImage load(String path) throws Exception {
            ResourceLocation loc = new ResourceLocation(ExtraWeather.MODID, path);
            InputStream in = resources.getResource(loc).getInputStream();
            try {
                return ImageIO.read(in);
            } finally {
                in.close();
            }
        }

        private static BufferedImage normalizeDust(BufferedImage source) {
            BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(),
                    BufferedImage.TYPE_INT_ARGB);
            int sand = (DUST_RED << RED_SHIFT) | (DUST_GREEN << GREEN_SHIFT) | DUST_BLUE;
            for (int x = 0; x < source.getWidth(); x++) {
                for (int y = 0; y < source.getHeight(); y++) {
                    int pixel = source.getRGB(x, y);
                    int alpha = alpha(pixel);
                    boolean empty = alpha < DUST_CUTOFF || gray(pixel) < DUST_CUTOFF;
                    result.setRGB(x, y, empty ? TRANSPARENT : withAlpha(sand, alpha));
                }
            }
            return result;
        }

        /** Keep grayscale-alpha sprites from becoming black RGB rectangles. */
        private static BufferedImage normalizeAlphaSprite(BufferedImage source) {
            BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(),
                    BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < source.getWidth(); x++) {
                for (int y = 0; y < source.getHeight(); y++) {
                    int pixel = source.getRGB(x, y);
                    // fog_dithered stores most of its mask in grayscale; using
                    // alpha alone turns its black background into solid quads.
                    int alpha = alpha(pixel) * gray(pixel) / MAX_CHANNEL;
                    result.setRGB(x, y, withAlpha(RGB_MASK, alpha));
                }
            }
            return result;
        }

        /** Build lightly dithered streak variants so rain is not a solid repeated line. */
        private void putRainFrames(BufferedImage source) {
            put(AtlasFrames.STREAK, source);
            putRainLineFrames(source);
            Random random = new Random(STREAK_SEED);
            for (int variant = 0; variant < AtlasFrames.STREAK_VARIANTS; variant++) {
                BufferedImage frame = new BufferedImage(source.getWidth(), source.getHeight(),
                        BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < source.getHeight(); y++) {
                    for (int x = 0; x < source.getWidth(); x++) {
                        int pixel = source.getRGB(x, y);
                        int alpha = alpha(pixel);
                        if (alpha > 0) {
                            // Random transparent grains break up overlapping drops
                            // while retaining the main silhouette of the streak.
                            alpha = random.nextFloat() < STREAK_HOLE_CHANCE ? 0
                                    : Math.round(alpha * (STREAK_ALPHA_FLOOR + random.nextFloat() * STREAK_ALPHA_SPREAD));
                        }
                        frame.setRGB(x, y, withAlpha(pixel, alpha));
                    }
                }
                put(AtlasFrames.numbered(AtlasFrames.STREAK, variant), frame);
            }
        }

        /**
         * Rain frames whose line fills the whole frame width. streak.png keeps
         * the drop in one 1px column of a 16px tile; with nearest filtering a
         * thin quad then samples the empty texels and distant drops flicker or
         * vanish. Here the quad width is the drop width, so RainFX can keep a
         * drop at least one screen pixel wide and fade alpha instead.
         */
        private void putRainLineFrames(BufferedImage source) {
            int column = brightestColumn(source);
            int srcH = source.getHeight();
            float[] alpha = new float[RAIN_LINE_HEIGHT];
            int[] rgb = new int[RAIN_LINE_HEIGHT];
            for (int y = 0; y < RAIN_LINE_HEIGHT; y++) {
                // linear resample of the source column (top = faint tail, bottom = head)
                float sy = (y + TEXEL_CENTER) * srcH / RAIN_LINE_HEIGHT - TEXEL_CENTER;
                int y0 = Math.max(0, Math.min(srcH - 1, (int) Math.floor(sy)));
                int y1 = Math.min(srcH - 1, y0 + 1);
                float f = Math.max(0.0f, Math.min(1.0f, sy - y0));
                int p0 = source.getRGB(column, y0);
                int p1 = source.getRGB(column, y1);
                float a = alpha(p0) * (1 - f) + alpha(p1) * f;
                // brighten the head a little: reads as a falling drop, not a wire
                float head = Math.max(0.0f, (y - RAIN_LINE_HEIGHT * HEAD_START) / (RAIN_LINE_HEIGHT * HEAD_SHARE));
                alpha[y] = Math.min(MAX_CHANNEL, a * (1.0f + HEAD_BOOST * head));
                rgb[y] = p1 & RGB_MASK;
            }
            BufferedImage plain = new BufferedImage(RAIN_LINE_WIDTH, RAIN_LINE_HEIGHT, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < RAIN_LINE_HEIGHT; y++) {
                fillRow(plain, y, withAlpha(rgb[y], Math.round(alpha[y])));
            }
            put(AtlasFrames.RAIN, plain);
            Random random = new Random(RAIN_LINE_SEED);
            for (int variant = 0; variant < AtlasFrames.RAIN_VARIANTS; variant++) {
                BufferedImage frame = new BufferedImage(RAIN_LINE_WIDTH, RAIN_LINE_HEIGHT, BufferedImage.TYPE_INT_ARGB);
                // each variant gets its own tail length so overlapping drops differ
                float tail = TAIL_MIN + TAIL_SPREAD * random.nextFloat();
                for (int y = 0; y < RAIN_LINE_HEIGHT; y++) {
                    float pos = (float) y / (RAIN_LINE_HEIGHT - 1);
                    float cut = Math.max(0.0f, Math.min(1.0f, (pos - (1.0f - tail)) / TAIL_FADE));
                    float grain = y >= RAIN_LINE_HEIGHT - SOLID_HEAD_TEXELS ? 1.0f
                            : random.nextFloat() < GRAIN_HOLE_CHANCE ? GRAIN_HOLE_ALPHA
                            : GRAIN_FLOOR + random.nextFloat() * GRAIN_SPREAD;
                    fillRow(frame, y, withAlpha(rgb[y], Math.round(alpha[y] * cut * grain)));
                }
                put(AtlasFrames.numbered(AtlasFrames.RAIN, variant), frame);
            }
        }

        private static int brightestColumn(BufferedImage source) {
            int column = 0;
            long best = -1;
            for (int x = 0; x < source.getWidth(); x++) {
                long sum = 0;
                for (int y = 0; y < source.getHeight(); y++) sum += alpha(source.getRGB(x, y));
                if (sum > best) {
                    best = sum;
                    column = x;
                }
            }
            return column;
        }

        private static void fillRow(BufferedImage image, int y, int pixel) {
            for (int x = 0; x < image.getWidth(); x++) image.setRGB(x, y, pixel);
        }

        /**
         * drop.png contains four 4x4 splash variants. Supported layouts are
         * 16x4 (horizontal strip), 4x16 (vertical strip), and 8x8 (2x2 grid).
         * If an older resource pack does not contain drop.png, tiny generated
         * fallbacks keep the whole dynamic atlas alive instead of breaking rain.
         */
        private void putDropFrames() {
            BufferedImage drop;
            try {
                drop = load("textures/particle/drop.png");
            } catch (Exception missing) {
                LOG.warn("textures/particle/drop.png missing; using fallback splash sprites");
                for (int i = 0; i < AtlasFrames.DROP_VARIANTS; i++) putDrop(i, fallbackDrop(i));
                return;
            }
            int w = drop.getWidth();
            int h = drop.getHeight();
            int strip = DROP_TILE * AtlasFrames.DROP_VARIANTS;
            int grid = DROP_TILE * DROP_GRID;
            for (int i = 0; i < AtlasFrames.DROP_VARIANTS; i++) {
                int sx, sy;
                if (w >= strip && h >= DROP_TILE) {
                    sx = i * DROP_TILE;
                    sy = 0;
                } else if (w >= DROP_TILE && h >= strip) {
                    sx = 0;
                    sy = i * DROP_TILE;
                } else if (w >= grid && h >= grid) {
                    sx = (i & DROP_GRID_MASK) * DROP_TILE;
                    sy = (i / DROP_GRID) * DROP_TILE;
                } else {
                    throw new IllegalArgumentException("drop.png must contain four 4x4 frames; got " + w + "x" + h);
                }
                putDrop(i, drop.getSubimage(sx, sy, DROP_TILE, DROP_TILE));
            }
        }

        private void putDrop(int variant, BufferedImage image) {
            put(AtlasFrames.numbered(AtlasFrames.DROP, variant), image);
        }

        /** Compact blocky silhouettes; white RGB is tinted later by SplashFX. */
        private static BufferedImage fallbackDrop(int variant) {
            int[][] masks = {
                    {0, 1, 1, 0, 1, 1, 1, 1, 1, 1, 1, 1, 0, 1, 1, 0},
                    {0, 1, 0, 0, 1, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1, 0},
                    {0, 0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 0, 0, 1, 0, 0},
                    {0, 1, 1, 0, 1, 1, 1, 0, 0, 1, 1, 1, 0, 0, 1, 0}
            };
            int[] mask = masks[variant % masks.length];
            BufferedImage img = new BufferedImage(DROP_TILE, DROP_TILE, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < DROP_TILE; y++) {
                for (int x = 0; x < DROP_TILE; x++) {
                    img.setRGB(x, y, mask[y * DROP_TILE + x] != 0 ? OPAQUE_WHITE : TRANSPARENT);
                }
            }
            return img;
        }

        /** Упаковка «полками» слева направо; кадры не масштабируются. */
        private void put(String name, BufferedImage img) {
            int w = img.getWidth(), h = img.getHeight();
            if (cursorX + w > ATLAS_SIZE) {
                cursorX = 0;
                cursorY += rowHeight;
                rowHeight = 0;
            }
            if (cursorY + h > ATLAS_SIZE) {
                throw new IllegalStateException("dynamic atlas overflow at " + name);
            }
            g.drawImage(img, cursorX, cursorY, null);
            frames.put(name, new float[] {
                    cursorX / (float) ATLAS_SIZE + INSET,
                    cursorY / (float) ATLAS_SIZE + INSET,
                    (cursorX + w) / (float) ATLAS_SIZE - INSET,
                    (cursorY + h) / (float) ATLAS_SIZE - INSET});
            cursorX += w;
            rowHeight = Math.max(rowHeight, h);
        }
    }
}
