package com.garden.weather.particle.dust;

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
import com.garden.weather.client.wind.WindField;
import com.garden.weather.client.render.WeatherTextures;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Мелкая пылинка песчаной бури, окрашенная цветом поверхностного блока. */
@SideOnly(Side.CLIENT)
public class DustMoteFX extends WeatherParticle {

    @Override
    protected WeatherKind weatherKind() {
        return WeatherKind.SAND;
    }
    public DustMoteFX(World world, double x, double y, double z) {
        super(world, x, y, z, (float) (Math.max(0.10, ModConfig.Sand.moteSize)
                * (0.65 + world.rand.nextDouble() * 0.70)));
        this.particleMaxAge = 200;
        this.targetAlpha = 0.40f + world.rand.nextFloat() * 0.22f;
        float[] w = WindField.wind(x, z,
                (float) (ModConfig.Sand.windStrength * ModConfig.Sand.windMultiplier));
        this.motionX = w[0];
        this.motionZ = w[1];
        this.motionY = ModConfig.Sand.spawnOnGround ? 0.10 : -ModConfig.Sand.gravity * 0.04;
        this.setUv(DynamicAtlas.frame("dust"));
        this.particleIcon = WeatherTextures.dust;
        applySurfaceSandTint(world, x, z);
    }

    protected void applySurfaceSandTint(World world, double x, double z) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        int top = Math.max(0, world.getPrecipitationHeight(bx, bz) - 1);
        Block surface = world.getBlock(bx, top, bz);
        int color = surface.getMapColor(world.getBlockMetadata(bx, top, bz)).colorValue;
        float r = ((color >>> 16) & 0xFF) / 255.0f;
        float g = ((color >>> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        // Push the grayscale dust texture into a warmer sand palette.
        this.particleRed = 0.34f + r * 0.58f;
        this.particleGreen = 0.29f + g * 0.56f;
        this.particleBlue = 0.17f + b * 0.42f;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.isDead) return;
        Block at = this.worldObj.getBlock((int) this.posX, (int) this.posY, (int) this.posZ);
        if (at.isOpaqueCube()) {
            this.motionY = 0.01;
        } else {
            this.motionY = -ModConfig.Sand.gravity * 0.04;
            this.motionX *= 0.98;
            this.motionZ *= 0.98;
        }
    }

    @Override
    protected void fadeIfBeyondRadius() {
        // Sand is strongly advected horizontally. The normal weather radius
        // would delete the leeward half of the storm as soon as it crosses
        // the camera. Keep a broad transport corridor alive instead.
        double dx = this.posX - com.garden.weather.client.camera.ClientCamera.x;
        double dz = this.posZ - com.garden.weather.client.camera.ClientCamera.z;
        double radius = Math.max(96.0, ModConfig.particleRadius * 4.0);
        if (dx * dx + dz * dz > radius * radius) {
            this.fadingOut = true;
        }
    }

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        float t = distanceFactor(2.0f, Math.max(14.0f, ModConfig.particleRadius * 0.95f));
        float shade = lerp(1.18f, 0.56f, t);
        float alphaMul = lerp(1.08f, 0.52f, t);
        float sizeMul = lerp(1.10f, 0.85f, t);
        float red = this.particleRed;
        float green = this.particleGreen;
        float blue = this.particleBlue;
        float alpha = this.particleAlpha;
        this.particleRed *= shade;
        this.particleGreen *= shade;
        this.particleBlue *= shade;
        this.particleAlpha *= alphaMul;
        renderBillboard(tes, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY,
                this.particleScale * sizeMul, this.particleScale * sizeMul, 0.0f);
        this.particleRed = red;
        this.particleGreen = green;
        this.particleBlue = blue;
        this.particleAlpha = alpha;
    }
}
