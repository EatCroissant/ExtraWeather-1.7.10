package com.garden.weather.core.hooks;

import com.garden.weather.config.GlassOpacity;

/**
 * Vertex alphas the chunk builders give to glass, read on chunk-build threads.
 *
 * The ASM bridges are static entry points, so the current appearance is one
 * immutable value behind a volatile field: the main thread publishes a new
 * value, then asks the renderer to rebuild the chunk meshes.
 */
public final class GlassAppearance {
    static final int OPAQUE = 255;

    private static volatile GlassAppearance current = new GlassAppearance(GlassOpacity.DEFAULT, true);

    /** Alpha of the outer (near) surface. */
    public final int outerAlpha;
    /** Alpha of the inner (far) surface. */
    public final int innerAlpha;
    /** Draw the texture pattern inside the one-pixel frame of each face. */
    public final boolean ornament;

    private GlassAppearance(GlassOpacity opacity, boolean ornament) {
        this.outerAlpha = alpha(opacity.outer());
        this.innerAlpha = alpha(opacity.inner());
        this.ornament = ornament;
    }

    public static GlassAppearance current() {
        return current;
    }

    /** @return true when the meshes must be rebuilt to show the change. */
    public static boolean publish(GlassOpacity opacity, boolean ornament) {
        GlassAppearance next = new GlassAppearance(opacity, ornament);
        GlassAppearance previous = current;
        current = next;
        return previous.outerAlpha != next.outerAlpha || previous.innerAlpha != next.innerAlpha
                || previous.ornament != next.ornament;
    }

    /** The exposed window rim keeps the texture alpha on the outer surface. */
    public int rimAlpha() {
        return OPAQUE;
    }

    private static int alpha(float fraction) {
        return Math.round(Math.max(0f, Math.min(1f, fraction)) * OPAQUE);
    }
}
