package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Frames resolved once from a {@link SpriteSource}: a per-spawn
 * "name" + index string lookup is wasted work. Immutable, safe to share
 * between the main thread and the particle worker.
 */
@SideOnly(Side.CLIENT)
public final class SpriteSet {

    private final Sprite[] sprites;

    private SpriteSet(Sprite[] sprites) {
        this.sprites = sprites;
    }

    /** A single frame. */
    public static SpriteSet single(SpriteSource source, String name) {
        return new SpriteSet(new Sprite[] { Sprite.of(source.frame(name)) });
    }

    /** Frames {@code prefix0 .. prefix(count-1)}. */
    public static SpriteSet numbered(SpriteSource source, String prefix, int count) {
        Sprite[] sprites = new Sprite[count];
        for (int i = 0; i < count; i++) sprites[i] = Sprite.of(source.frame(AtlasFrames.numbered(prefix, i)));
        return new SpriteSet(sprites);
    }

    public int size() {
        return sprites.length;
    }

    /** Frame by index, clamped to the set; null when the atlas failed. */
    public Sprite get(int index) {
        return sprites[Math.max(0, Math.min(sprites.length - 1, index))];
    }

    public Sprite first() {
        return get(0);
    }
}
