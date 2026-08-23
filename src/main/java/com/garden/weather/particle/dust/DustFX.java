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
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Большой клуб пыли: средний слой бури, мягче и темнее ближних песчинок. */
@SideOnly(Side.CLIENT)
public class DustFX extends DustMoteFX {
    public DustFX(World world, double x, double y, double z) {
        super(world, x, y, z);
        this.particleScale = (float) Math.max(0.90, ModConfig.Sand.size * 0.85)
                + world.rand.nextFloat() * 0.70f;
        this.particleMaxAge = 120 + world.rand.nextInt(30);
        this.targetAlpha = 0.16f + world.rand.nextFloat() * 0.10f;
        this.motionY = ModConfig.Sand.spawnOnGround ? 0.08 : ModConfig.Sand.gravity - 0.1;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.isDead) return;
        Block below = this.worldObj.getBlock((int) this.posX,
                (int) (this.posY - 0.5), (int) this.posZ);
        if (below.isOpaqueCube()) {
            this.motionY = 0.01;
        }
    }

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        float t = distanceFactor(3.0f, Math.max(18.0f, ModConfig.particleRadius * 1.05f));
        float shade = lerp(0.98f, 0.42f, t);
        float alphaMul = lerp(0.92f, 0.36f, t);
        float bob = (float) (Math.sin(this.particleAge / 20.0) + 1.5) * 0.5f;
        float sizeMul = lerp(1.12f, 0.92f, t);
        float red = this.particleRed;
        float green = this.particleGreen;
        float blue = this.particleBlue;
        float alpha = this.particleAlpha;
        this.particleRed *= shade;
        this.particleGreen *= shade;
        this.particleBlue *= shade;
        this.particleAlpha *= alphaMul;
        renderBillboard(tes, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY,
                this.particleScale * bob * sizeMul,
                this.particleScale * bob * sizeMul,
                this.particleAge * 0.0025f);
        this.particleRed = red;
        this.particleGreen = green;
        this.particleBlue = blue;
        this.particleAlpha = alpha;
    }
}
