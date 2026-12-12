package com.garden.weather.client.world.climate;

import net.minecraft.world.biome.BiomeGenBase;

import java.util.Locale;

/** Weather-relevant properties of biomes, cached per biome id. */
public final class BiomeTraits {

    /**
     * Name fragments of desert biomes. Supports Biomes O' Plenty variants
     * without enabling every hot biome (savanna, beach, jungle, mesa forest).
     */
    private static final String[] DESERT_NAME_PARTS = { "desert", "dune", "arid", "xeric" };

    /** Biome rainfall is mapped to a spawn-rate factor in this range. */
    private static final float MIN_HUMIDITY = 0.5f;
    private static final float MAX_HUMIDITY = 1.5f;
    /** Humidity factor of a biome with zero rainfall before clamping. */
    private static final float HUMIDITY_OFFSET = 0.5f;
    private static final float NEUTRAL_HUMIDITY = 1.0f;

    private static final byte UNKNOWN = 0;
    private static final byte YES = 1;
    private static final byte NO = -1;

    private final byte[] desertCache = new byte[BiomeGenBase.getBiomeGenArray().length];

    public boolean isDesert(BiomeGenBase biome) {
        if (biome == null) return false;
        if (biome == BiomeGenBase.desert || biome == BiomeGenBase.desertHills) return true;
        int id = biome.biomeID;
        if (id < 0 || id >= desertCache.length) return matchesDesertName(biome);
        if (desertCache[id] == UNKNOWN) desertCache[id] = matchesDesertName(biome) ? YES : NO;
        return desertCache[id] == YES;
    }

    /** Spawn-rate factor: dry biomes get less rain than jungles. */
    public float humidity(BiomeGenBase biome) {
        if (biome == null) return NEUTRAL_HUMIDITY;
        return Math.max(MIN_HUMIDITY, Math.min(MAX_HUMIDITY, HUMIDITY_OFFSET + biome.rainfall));
    }

    private static boolean matchesDesertName(BiomeGenBase biome) {
        if (biome.biomeName == null) return false;
        String name = biome.biomeName.toLowerCase(Locale.ROOT);
        for (String part : DESERT_NAME_PARTS) {
            if (name.contains(part)) return true;
        }
        return false;
    }
}
