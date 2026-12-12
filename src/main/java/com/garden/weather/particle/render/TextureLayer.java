package com.garden.weather.particle.render;

import com.garden.weather.client.render.DynamicAtlas;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.ResourceLocation;

/** Texture a particle's sprite lives in; particles are drawn in one batch per layer. */
@SideOnly(Side.CLIENT)
public enum TextureLayer {
    WEATHER_ATLAS(DynamicAtlas.LOCATION),
    BLOCKS(TextureMap.locationBlocksTexture);

    private final ResourceLocation texture;

    TextureLayer(ResourceLocation texture) {
        this.texture = texture;
    }

    public ResourceLocation texture() {
        return texture;
    }
}
