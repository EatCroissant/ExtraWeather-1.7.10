package com.garden.weather.client.world.snapshot;

import com.garden.weather.client.world.ChunkGeometry;

import net.minecraft.block.Block;
import net.minecraft.block.BlockSand;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;

/**
 * Builds the static layer from a real chunk. Main thread only: this is the
 * single place of the weather that reads blocks for the snapshot.
 */
final class ColumnScanner {

    /** MapColor.airColor: the column has no top block inside the world height. */
    static final int NO_MAP_COLOR = 0;

    void scanColumn(World world, Chunk chunk, ChunkColumns out, int localX, int localZ) {
        int surface = chunk.getPrecipitationHeight(localX, localZ);
        // Biome arrays arrive with the chunk packet; the chunk manager is only
        // a fallback for columns the server did not send.
        BiomeGenBase biome = chunk.getBiomeGenForWorldCoords(localX, localZ, world.getWorldChunkManager());
        int topY = surface - 1;
        boolean liquid = false;
        boolean sand = false;
        int mapColor = NO_MAP_COLOR;
        if (ChunkGeometry.isInsideHeight(topY)) {
            Block top = chunk.getBlock(localX, topY, localZ);
            liquid = top.getMaterial().isLiquid();
            sand = top instanceof BlockSand;
            mapColor = top.getMapColor(chunk.getBlockMetadata(localX, topY, localZ)).colorIndex;
        }
        out.setTerrain(ChunkGeometry.columnIndex(localX, localZ), surface, biome.biomeID, mapColor, liquid, sand);
    }
}
