package com.garden.weather.particle.water;

import com.garden.weather.particle.*;
import com.garden.weather.particle.atmospheric.*;
import com.garden.weather.particle.dust.*;
import com.garden.weather.particle.fog.*;
import com.garden.weather.particle.marker.*;
import com.garden.weather.particle.rain.*;
import com.garden.weather.particle.snow.*;
import com.garden.weather.particle.water.*;

import com.garden.weather.client.effects.ClientStuff;
import com.garden.weather.client.render.DynamicAtlas;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Расходящаяся рябь на поверхности воды: кадры ripple0-7 по одному за тик. */
@SideOnly(Side.CLIENT)
public class RippleFX extends WeatherParticle {
    public RippleFX(World world, double x, double y, double z) {
        this(world, x, y, z, 0.25f);
    }

    public RippleFX(World world, double x, double y, double z, float scale) {
        super(world, x, y, z, Math.max(0.12f, scale));
        // привязка к сетке 1/16, как в оригинале
        this.posX = Math.floor(x * 16.0) / 16.0 + 0.03125;
        this.posZ = Math.floor(z * 16.0) / 16.0 + 0.03125;
        this.particleMaxAge = 9;
        this.targetAlpha = 0.3f;
        this.setUv(DynamicAtlas.frame("ripple0"));
        // рябь на воде красится цветом водяной группы, а не белым
        ClientStuff.applyWaterTint(this, world, x, z);
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.particleAge++ >= this.particleMaxAge) {
            this.setDead();
            return;
        }
        this.setUv(DynamicAtlas.frame("ripple" + Math.min(7, this.particleAge)));
        this.particleAlpha = 0.3f + (this.particleAge / 9.0f) * 0.7f;
    }

    @Override
    protected void fadeIfBeyondRadius() {}

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        renderFlat(tes, partialTicks, this.particleScale, this.particleScale, 0.0f);
    }
}
