package com.garden.weather.client.render;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import com.garden.weather.ExtraWeather;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Динамический атлас погодных частиц: исходные png собираются в один лист
 * в памяти и регистрируются как DynamicTexture. frame(name) отдаёт
 * uv-координаты кадра в формате [minU, minV, maxU, maxV].
 */
@SideOnly(Side.CLIENT)
public final class DynamicAtlas {
    public static final ResourceLocation LOCATION =
            new ResourceLocation(ExtraWeather.MODID, "textures/atlas/dynamic.png");

    private static final int ATLAS_SIZE = 2048;
    // полутексель-отступ против «протекания» соседних кадров
    private static final float INSET = 0.5f / ATLAS_SIZE;

    private static final Map<String, float[]> FRAMES = new HashMap<String, float[]>();
    private static int cursorX;
    private static int cursorY;
    private static int rowHeight;

    public static void init() {
        if (!FRAMES.isEmpty()) return;
        try {
            BufferedImage atlas = new BufferedImage(ATLAS_SIZE, ATLAS_SIZE, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = atlas.createGraphics();
            try {
                put(g, "dust", normalizeDust(load("textures/particle/dust.png")));
                put(g, "fog", normalizeAlphaSprite(load("textures/particle/fog_dithered.png")));
                put(g, "ground_fog", normalizeAlphaSprite(load("textures/particle/ground_fog.png")));
                putRainFrames(g, load("textures/particle/streak.png"));
                putDropFrames(g);
                // weather_snow.png — вертикальная лента 16×256: шестнадцать тайлов 16×16
                BufferedImage snow = load("textures/blocks/weather_snow.png");
                for (int i = 0; i < 16; i++) {
                    put(g, "snow" + i, snow.getSubimage(0, i * 16, 16, 16));
                }
                for (int i = 0; i < 8; i++) {
                    put(g, "ripple" + i, load("textures/blocks/weather_ripple" + i + ".png"));
                }
            } finally {
                g.dispose();
            }
            Minecraft.getMinecraft().getTextureManager()
                    .loadTexture(LOCATION, new DynamicTexture(atlas));
            System.out.println("[ExtraWeather] dynamic atlas built: " + FRAMES.size() + " frames");
        } catch (Exception e) {
            System.err.println("[ExtraWeather] failed to build dynamic atlas: " + e);
        }
    }

    /** uv кадра или null, если атлас не собрался. */
    public static float[] frame(String name) {
        return FRAMES.get(name);
    }

    private static BufferedImage load(String path) throws Exception {
        ResourceLocation loc = new ResourceLocation(ExtraWeather.MODID, path);
        InputStream in = Minecraft.getMinecraft().getResourceManager().getResource(loc).getInputStream();
        try {
            return ImageIO.read(in);
        } finally {
            in.close();
        }
    }

    private static BufferedImage normalizeDust(BufferedImage source) {
        BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < source.getWidth(); x++) {
            for (int y = 0; y < source.getHeight(); y++) {
                int pixel = source.getRGB(x, y);
                int alpha = (pixel >>> 24) & 0xFF;
                int gray = pixel & 0xFF;
                if (alpha < 8 || gray < 8) {
                    result.setRGB(x, y, 0x00000000);
                } else {
                    // The reference dust is a pale neutral sand particle,
                    // not saturated yellow-orange.
                    int sand = (alpha << 24) | (0xDF << 16) | (0xDC << 8) | 0xC9;
                    result.setRGB(x, y, sand);
                }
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
                int sourceAlpha = (pixel >>> 24) & 0xFF;
                int gray = pixel & 0xFF;
                // fog_dithered stores most of its mask in grayscale; using
                // alpha alone turns its black background into solid quads.
                int alpha = sourceAlpha * gray / 255;
                result.setRGB(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        return result;
    }

    /** Build lightly dithered streak variants so rain is not a solid repeated line. */
    private static void putRainFrames(Graphics2D g, BufferedImage source) {
        put(g, "streak", source);
        Random random = new Random(0x5241494EL);
        for (int variant = 0; variant < 8; variant++) {
            BufferedImage frame = new BufferedImage(source.getWidth(), source.getHeight(),
                    BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < source.getHeight(); y++) {
                for (int x = 0; x < source.getWidth(); x++) {
                    int pixel = source.getRGB(x, y);
                    int alpha = (pixel >>> 24) & 0xFF;
                    if (alpha > 0) {
                        // Random transparent grains break up overlapping drops
                        // while retaining the main silhouette of the streak.
                        if (random.nextFloat() < 0.16f) {
                            alpha = 0;
                        } else {
                            alpha = Math.round(alpha * (0.62f + random.nextFloat() * 0.38f));
                        }
                    }
                    frame.setRGB(x, y, (pixel & 0x00FFFFFF) | (alpha << 24));
                }
            }
            put(g, "streak" + variant, frame);
        }
    }


    /**
     * drop.png contains four 4x4 splash variants. Supported layouts are
     * 16x4 (horizontal strip), 4x16 (vertical strip), and 8x8 (2x2 grid).
     * If an older resource pack does not contain drop.png, tiny generated
     * fallbacks keep the whole dynamic atlas alive instead of breaking rain.
     */
    private static void putDropFrames(Graphics2D g) throws Exception {
        BufferedImage drop;
        try {
            drop = load("textures/particle/drop.png");
        } catch (Exception missing) {
            System.err.println("[ExtraWeather] textures/particle/drop.png missing; using fallback splash sprites");
            for (int i = 0; i < 4; i++) {
                put(g, "drop" + i, fallbackDrop(i));
            }
            return;
        }

        int w = drop.getWidth();
        int h = drop.getHeight();
        if (w >= 16 && h >= 4) {
            for (int i = 0; i < 4; i++) {
                put(g, "drop" + i, drop.getSubimage(i * 4, 0, 4, 4));
            }
            return;
        }
        if (w >= 4 && h >= 16) {
            for (int i = 0; i < 4; i++) {
                put(g, "drop" + i, drop.getSubimage(0, i * 4, 4, 4));
            }
            return;
        }
        if (w >= 8 && h >= 8) {
            for (int i = 0; i < 4; i++) {
                int sx = (i & 1) * 4;
                int sy = (i >> 1) * 4;
                put(g, "drop" + i, drop.getSubimage(sx, sy, 4, 4));
            }
            return;
        }
        throw new IllegalArgumentException("drop.png must contain four 4x4 frames; got " + w + "x" + h);
    }

    private static BufferedImage fallbackDrop(int variant) {
        BufferedImage img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        // Compact blocky silhouettes; white RGB is tinted later by SplashFX.
        int[][] masks = {
                {0,1,1,0, 1,1,1,1, 1,1,1,1, 0,1,1,0},
                {0,1,0,0, 1,1,1,0, 1,1,1,1, 0,1,1,0},
                {0,0,1,0, 0,1,1,1, 1,1,1,0, 0,1,0,0},
                {0,1,1,0, 1,1,1,0, 0,1,1,1, 0,0,1,0}
        };
        int[] mask = masks[variant & 3];
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                img.setRGB(x, y, mask[y * 4 + x] != 0 ? 0xFFFFFFFF : 0x00000000);
            }
        }
        return img;
    }

    /** Упаковка «полками» слева направо; кадры не масштабируются. */
    private static synchronized void put(Graphics2D g, String name, BufferedImage img) {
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
        FRAMES.put(name, new float[]{
                cursorX / (float) ATLAS_SIZE + INSET,
                cursorY / (float) ATLAS_SIZE + INSET,
                (cursorX + w) / (float) ATLAS_SIZE - INSET,
                (cursorY + h) / (float) ATLAS_SIZE - INSET});
        cursorX += w;
        rowHeight = Math.max(rowHeight, h);
    }

    private DynamicAtlas() {}
}
