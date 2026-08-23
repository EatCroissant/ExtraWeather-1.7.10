package com.garden.weather.particle.fog;

import com.garden.weather.particle.*;
import com.garden.weather.particle.atmospheric.*;
import com.garden.weather.particle.dust.*;
import com.garden.weather.particle.fog.*;
import com.garden.weather.particle.marker.*;
import com.garden.weather.particle.rain.*;
import com.garden.weather.particle.snow.*;
import com.garden.weather.particle.water.*;

import com.garden.weather.ModConfig;
import com.garden.weather.client.render.DynamicAtlas;
import com.garden.weather.client.effects.ParticleManager;
import com.garden.weather.particle.marker.FogMarker;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Приземный туман: огромный плоский квад цвета тумана биома. */
@SideOnly(Side.CLIENT)
public class GroundFogFX extends WeatherParticle implements FogMarker {
    public GroundFogFX(World world, double x, double y, double z) {
        super(world, x, y, z, (float) ModConfig.GroundFog.size);
        this.particleMaxAge = 30000;
        this.motionX = 0.005 * (world.rand.nextDouble() * 2 - 1);
        this.motionZ = 0.005 * (world.rand.nextDouble() * 2 - 1);
        this.motionY = 0.0;
        this.targetAlpha = 0.4f;
        this.setUv(DynamicAtlas.frame("ground_fog"));
        int fog = world.getBiomeGenForCoords((int) x, (int) z).getSkyColorByTemp(0f);
        this.particleRed = ((fog >>> 16) & 0xFF) / 255f;
        this.particleGreen = ((fog >>> 8) & 0xFF) / 255f;
        this.particleBlue = (fog & 0xFF) / 255f;
    }

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        float roll = this.particleAge * 0.002f;
        // как в 1.20: квад 2×size блоков (16 при size=8), dithered-текстура
        // растянута на весь квад — дымка, а не квадрат в один блок
        renderFlat(tes, partialTicks, this.particleScale, this.particleScale, roll);
    }
}
