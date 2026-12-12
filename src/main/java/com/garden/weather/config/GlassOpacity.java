package com.garden.weather.config;

/**
 * Opacity of the two surfaces a glass block is drawn with, as a multiplier of
 * the texture alpha. The outer surface is the winding that faces the viewer
 * from outside the glass volume (the near pane surface); the inner surface is
 * the reversed winding seen through the glass (the far pane surface).
 *
 * The display name is "[outer inner]", e.g. "[1 .75]".
 */
public enum GlassOpacity {
    FULL_FULL(Level.FULL, Level.FULL),
    FULL_THREE_QUARTERS(Level.FULL, Level.THREE_QUARTERS),
    FULL_HALF(Level.FULL, Level.HALF),
    HALF_HALF(Level.HALF, Level.HALF),
    HALF_FULL(Level.HALF, Level.FULL),
    THREE_QUARTERS_FULL(Level.THREE_QUARTERS, Level.FULL);

    /** 100% outside, ~70% inside. */
    public static final GlassOpacity DEFAULT = FULL_THREE_QUARTERS;

    private final Level outer;
    private final Level inner;

    GlassOpacity(Level outer, Level inner) {
        this.outer = outer;
        this.inner = inner;
    }

    /** Opacity of the near (outer) surface, 0..1. */
    public float outer() {
        return outer.fraction;
    }

    /** Opacity of the far (inner) surface, 0..1. */
    public float inner() {
        return inner.fraction;
    }

    /** Lenient parse of a config value: the enum name or the "[a b]" label. */
    public static GlassOpacity parse(String value) {
        for (GlassOpacity mode : values()) {
            if (mode.name().equalsIgnoreCase(value) || mode.toString().equals(value)) return mode;
        }
        return DEFAULT;
    }

    @Override
    public String toString() {
        return "[" + outer.label + " " + inner.label + "]";
    }

    private enum Level {
        FULL(1f, "1"),
        THREE_QUARTERS(0.75f, ".75"),
        HALF(0.5f, ".5");

        final float fraction;
        final String label;

        Level(float fraction, String label) {
            this.fraction = fraction;
            this.label = label;
        }
    }
}
