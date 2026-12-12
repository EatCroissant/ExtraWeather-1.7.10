package com.garden.weather.client.world.snapshot;

import com.garden.weather.client.world.ChunkGeometry;
import com.garden.weather.client.world.climate.BiomeTraits;
import com.garden.weather.client.world.climate.PrecipitationType;

import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Builds the dynamic layer from the static one. Reads no blocks: only the
 * biome and its temperature at the stored surface height.
 */
final class ClimateClassifier {

    /** {@code canSnowAtBody} argument: temperature only, no light/block test. */
    private static final boolean CHECK_LIGHT = false;

    private final BiomeTraits traits;

    ClimateClassifier(BiomeTraits traits) {
        this.traits = traits;
    }

    void classifyChunk(World world, ChunkColumns columns, long epoch) {
        for (int index = 0; index < ChunkGeometry.COLUMNS; index++) {
            classifyColumn(world, columns, index);
        }
        columns.markClimate(epoch);
    }

    void classifyColumn(World world, ChunkColumns columns, int index) {
        int x = (columns.chunkX << ChunkGeometry.SHIFT) | (index & ChunkGeometry.MASK);
        int z = (columns.chunkZ << ChunkGeometry.SHIFT) | (index >> ChunkGeometry.SHIFT);
        columns.setPrecipitation(index, classify(world, columns, index, x, z));
    }

    private PrecipitationType classify(World world, ChunkColumns columns, int index, int x, int z) {
        BiomeGenBase biome = BiomeGenBase.getBiome(columns.biomeId(index));
        // Temperature alone decides: altitude inside one biome (Extreme Hills
        // has rain and snow), and Serene Seasons replaces canSnowAtBody with
        // its seasonal temperature. Not getEnableSnow(): Serene Seasons turns
        // it into "renders rain or snow", true for every rainy biome.
        if (world.canSnowAtBody(x, columns.rawSurface(index), z, CHECK_LIGHT)) {
            return PrecipitationType.SNOW;
        }
        if (biome.canSpawnLightningBolt()) return PrecipitationType.RAIN;
        if (columns.isSandTop(index) && traits.isDesert(biome)) return PrecipitationType.SAND;
        return PrecipitationType.NONE;
    }
}
