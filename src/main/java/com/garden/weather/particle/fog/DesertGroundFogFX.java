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
import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.client.wind.WindField;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Reference-style desert haze: a horizontal ground-fog quad with desert
 * surface tint. The existing SandFogFX remains available as the old path.
 */
@SideOnly(Side.CLIENT)
public final class DesertGroundFogFX extends GroundFogFX {
    public DesertGroundFogFX(World world, double x, double y, double z) {
        super(world, x, y, z);
        this.particleMaxAge = 140;
        this.particleScale = 3.5f;
        float sun = world.getSunBrightness(1.0f);
        float density = world.isThundering() ? 1.0f : (sun > 0.55f ? 0.55f : 0.80f);
        this.targetAlpha = (0.14f + world.rand.nextFloat() * 0.08f) * density;

        float[] wind = WindField.wind(x, z, (float) (ModConfig.Sand.windStrength
                * ModConfig.Sand.windMultiplier * 0.55));
        this.motionX = wind[0];
        this.motionY = 0.0;
        this.motionZ = wind[1];

        applySurfaceColor(world, x, z);
        clampToSurface();
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.isDead) return;
        clampToSurface();
        int bx = (int) Math.floor(this.posX);
        int bz = (int) Math.floor(this.posZ);
        int surface = Math.max(1, this.worldObj.getPrecipitationHeight(bx, bz) - 1);
        Block block = this.worldObj.getBlock(bx, surface, bz);
        if (block.getMaterial().isLiquid()) {
            this.fadingOut = true;
            return;
        }
        applySurfaceColor(this.worldObj, this.posX, this.posZ);
    }

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        float t = distanceFactor(4.0f, Math.max(22.0f, ModConfig.particleRadius * 1.2f));
        float shade = lerp(0.96f, 0.46f, t);
        float alphaMul = lerp(0.95f, 0.58f, t);
        float red = this.particleRed;
        float green = this.particleGreen;
        float blue = this.particleBlue;
        float alpha = this.particleAlpha;
        this.particleRed *= shade;
        this.particleGreen *= shade;
        this.particleBlue *= shade;
        this.particleAlpha *= alphaMul;
        renderFlat(tes, partialTicks, this.particleScale, this.particleScale,
                this.particleAge * 0.0015f);
        this.particleRed = red;
        this.particleGreen = green;
        this.particleBlue = blue;
        this.particleAlpha = alpha;
    }

    private void clampToSurface() {
        int bx = (int) Math.floor(this.posX);
        int bz = (int) Math.floor(this.posZ);
        int surface = this.worldObj.getPrecipitationHeight(bx, bz);
        this.posY = surface + 0.08 + this.worldObj.rand.nextDouble() * 0.16;
        this.prevPosY = this.posY;
    }

    private void applySurfaceColor(World world, double x, double z) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        int surface = Math.max(1, world.getPrecipitationHeight(bx, bz) - 1);
        Block block = world.getBlock(bx, surface, bz);
        int color = block.getMapColor(world.getBlockMetadata(bx, surface, bz)).colorValue;
        float r = ((color >>> 16) & 0xFF) / 255.0f;
        float g = ((color >>> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        this.particleRed = 0.36f + r * 0.40f;
        this.particleGreen = 0.32f + g * 0.38f;
        this.particleBlue = 0.20f + b * 0.28f;
    }

    @Override
    protected void fadeIfBeyondRadius() {
        double dx = this.posX - ClientCamera.x;
        double dz = this.posZ - ClientCamera.z;
        double radius = Math.max(96.0, ModConfig.particleRadius * 4.0);
        if (dx * dx + dz * dz > radius * radius) {
            this.setDead();
        }
    }
}
