package com.garden.weather.client.world.climate;

/** What falls on a column. Stored as {@link #ordinal()} in byte arrays. */
public enum PrecipitationType {
    NONE,
    RAIN,
    SNOW,
    SAND;

    private static final PrecipitationType[] BY_ORDINAL = values();

    public static PrecipitationType fromOrdinal(int ordinal) {
        return BY_ORDINAL[ordinal];
    }
}
