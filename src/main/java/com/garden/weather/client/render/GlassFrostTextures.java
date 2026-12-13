package com.garden.weather.client.render;

import com.garden.weather.core.hooks.GlassFaceHooks;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.block.Block;
import net.minecraft.block.BlockPane;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.TextureStitchEvent;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Composites static glass sprites at resource reload so terrain still samples its usual atlas. */
public final class GlassFrostTextures {
    private static final ResourceLocation MASK = new ResourceLocation("particlerain", "textures/glass/frost.png");
    private static final int MASK_SIZE = 16;
    private static final int MASK_COLUMNS = 4;
    private static final int MASK_COUNT = 16;
    private static final int GRADES = 2;
    private static final int PIXEL_BUDGET = 512 * 1024;
    private static final int FROST_PIXEL_BUDGET = PIXEL_BUDGET / ((MASK_COUNT - 1) * GRADES);

    private static volatile Map<String, TextureAtlasSprite[]> ready = Collections.emptyMap();
    private final Map<String, TextureAtlasSprite[]> pending = new HashMap<>();

    @SubscribeEvent
    public void stitch(TextureStitchEvent.Pre event) {
        if (event.map.getTextureType() != 0) return;
        pending.clear();
        Minecraft mc = Minecraft.getMinecraft();
        IResourceManager resources = mc.getResourceManager();
        BufferedImage mask;
        try {
            mask = read(resources, MASK);
        } catch (IOException unavailable) {
            return;
        }
        if (mask == null || mask.getWidth() != MASK_SIZE * MASK_COLUMNS
                || mask.getHeight() < MASK_SIZE * MASK_COLUMNS) return;

        Set<String> seen = new HashSet<>();
        int remaining = FROST_PIXEL_BUDGET;
        for (Object value : Block.blockRegistry) {
            Block block = (Block) value;
            if (!GlassFaceHooks.supports(block) && !GlassFaceHooks.supportsPane(block)) continue;
            for (int meta = 0; meta < 16; meta++) {
                for (int side = 0; side < 6; side++) {
                    IIcon icon;
                    try {
                        icon = baseIcon(block, side, meta);
                    } catch (IndexOutOfBoundsException unusedMetadata) {
                        continue;
                    }
                    if (icon == null || event.map.getTextureExtry(icon.getIconName()) != icon
                            || !seen.add(icon.getIconName())) continue;
                    ResourceLocation name = new ResourceLocation(icon.getIconName());
                    ResourceLocation file = new ResourceLocation(name.getResourceDomain(),
                            "textures/blocks/" + name.getResourcePath() + ".png");
                    BufferedImage base;
                    try {
                        base = read(resources, file);
                    } catch (IOException unavailable) {
                        continue;
                    }
                    if (base == null || base.getWidth() != base.getHeight()
                            || Integer.bitCount(base.getWidth()) != 1) continue;
                    int pixels = base.getWidth() * base.getHeight();
                    if (pixels > remaining) continue;
                    remaining -= pixels;
                    TextureAtlasSprite[] variants = new TextureAtlasSprite[MASK_COUNT * GRADES];
                    for (int grade = 0; grade < GRADES; grade++) {
                        for (int edges = 1; edges < MASK_COUNT; edges++) {
                            int index = grade * MASK_COUNT + edges;
                            String spriteName = "particlerain:frozen/" + name.getResourceDomain() + "/"
                                    + name.getResourcePath() + "/" + index;
                            BufferedImage image = composite(base, mask, edges, grade == 0 ? 0.45f : 0.90f);
                            FrostSprite sprite = new FrostSprite(spriteName, image, mc.gameSettings.mipmapLevels,
                                    mc.gameSettings.anisotropicFiltering > 1);
                            if (event.map.setTextureEntry(spriteName, sprite)) variants[index] = sprite;
                        }
                    }
                    pending.put(icon.getIconName(), variants);
                }
            }
        }
    }

    @SubscribeEvent
    public void stitched(TextureStitchEvent.Post event) {
        if (event.map.getTextureType() != 0) return;
        Map<String, TextureAtlasSprite[]> uploaded = new HashMap<>();
        for (Map.Entry<String, TextureAtlasSprite[]> entry : pending.entrySet()) {
            boolean complete = true;
            TextureAtlasSprite[] variants = entry.getValue();
            for (int i = 0; i < variants.length; i++) {
                if (i % MASK_COUNT == 0) continue;
                TextureAtlasSprite sprite = variants[i];
                complete &= sprite != null && event.map.getAtlasSprite(sprite.getIconName()) == sprite;
            }
            if (complete) uploaded.put(entry.getKey(), variants);
        }
        ready = uploaded;
        pending.clear();
    }

    public static boolean supports(IIcon icon) {
        return icon != null && ready.containsKey(icon.getIconName());
    }

    public static IIcon baseIcon(Block block, int side, int meta) {
        if (block instanceof BlockPane) {
            return side < 2 ? ((BlockPane) block).func_150097_e() : block.getIcon(0, meta);
        }
        return block.getIcon(side, meta);
    }

    public static IIcon variant(IIcon base, int index) {
        TextureAtlasSprite[] variants = base == null ? null : ready.get(base.getIconName());
        return variants == null ? null : variants[index];
    }

    private static BufferedImage read(IResourceManager resources, ResourceLocation file) throws IOException {
        try (InputStream input = resources.getResource(file).getInputStream()) {
            return ImageIO.read(input);
        }
    }

    static BufferedImage composite(BufferedImage base, BufferedImage mask, int edges, float opacity) {
        int size = base.getWidth();
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        int tileX = edges % MASK_COLUMNS * MASK_SIZE, tileY = edges / MASK_COLUMNS * MASK_SIZE;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int glass = base.getRGB(x, y);
                int frost = mask.getRGB(tileX + x * MASK_SIZE / size, tileY + y * MASK_SIZE / size);
                float frostAlpha = (frost >>> 24) / 255f * opacity;
                if (frostAlpha == 0f) {
                    image.setRGB(x, y, glass);
                    continue;
                }
                float glassWeight = (glass >>> 24) / 255f * (1f - frostAlpha);
                float alpha = frostAlpha + glassWeight;
                int argb = Math.round(alpha * 255f) << 24;
                for (int shift = 0; shift < 24; shift += 8) {
                    int blended = Math.round(((frost >>> shift & 255) * frostAlpha
                            + (glass >>> shift & 255) * glassWeight) / alpha);
                    argb |= blended << shift;
                }
                image.setRGB(x, y, argb);
            }
        }
        return image;
    }

    private static final class FrostSprite extends TextureAtlasSprite {
        private BufferedImage[] images;
        private final boolean anisotropic;

        FrostSprite(String name, BufferedImage image, int mipmaps, boolean anisotropic) {
            super(name);
            images = new BufferedImage[mipmaps + 1];
            images[0] = image;
            this.anisotropic = anisotropic;
        }

        @Override
        public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
            return true;
        }

        @Override
        public boolean load(IResourceManager manager, ResourceLocation location) {
            loadSprite(images, null, anisotropic);
            images = null;
            return false;
        }
    }
}
