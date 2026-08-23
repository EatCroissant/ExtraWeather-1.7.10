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

/**
 * Blocky rain-impact droplet. drop.png provides four 4x4 variants; each
 * particle randomly selects one and renders it as a small square billboard.
 */
@SideOnly(Side.CLIENT)
public class SplashFX extends WeatherParticle {
    private final float roll;

    public SplashFX(World world, double x, double y, double z) {
        this(world, x, y, z, 0.0f, 0.0f);
    }

    public SplashFX(World world, double x, double y, double z,
            float rainWindX, float rainWindZ) {
        this(world, x, y, z, rainWindX, rainWindZ, 1.0f, 1.0f);
    }

    /** Stronger/scaled variant used when an entity or item enters water. */
    public SplashFX(World world, double x, double y, double z,
            float driftX, float driftZ, float impulse, float sizeMultiplier) {
        super(world, x, y, z, (0.045f + world.rand.nextFloat() * 0.035f)
                * Math.max(0.65f, sizeMultiplier));
        impulse = Math.max(0.55f, Math.min(2.5f, impulse));
        this.particleMaxAge = 7 + world.rand.nextInt(5) + (int) ((impulse - 1.0f) * 2.0f);
        this.targetAlpha = 0.72f + world.rand.nextFloat() * 0.23f;
        this.particleAlpha = 0.42f;

        double angle = world.rand.nextDouble() * Math.PI * 2.0;
        double speed = (0.035 + world.rand.nextDouble() * 0.075) * impulse;
        this.motionX = Math.cos(angle) * speed + driftX * 0.08;
        this.motionZ = Math.sin(angle) * speed + driftZ * 0.08;
        this.motionY = (0.095 + world.rand.nextDouble() * 0.085) * impulse;

        this.roll = world.rand.nextInt(4) * (float) (Math.PI * 0.5);
        this.setUv(DynamicAtlas.frame("drop" + world.rand.nextInt(4)));

        int tint = ClientStuff.getWaterTintARGB(world, x, z);
        float r = ((tint >>> 16) & 0xFF) / 255.0f;
        float g = ((tint >>> 8) & 0xFF) / 255.0f;
        float b = (tint & 0xFF) / 255.0f;
        // Keep biome identity but avoid electric-blue glowing splashes.
        this.particleRed = 0.56f + r * 0.44f;
        this.particleGreen = 0.58f + g * 0.42f;
        this.particleBlue = 0.64f + b * 0.36f;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.isDead) return;
        this.motionY -= 0.038;
        this.motionX *= 0.90;
        this.motionY *= 0.96;
        this.motionZ *= 0.90;

        if (this.motionY < 0.0) {
            int bx = (int) Math.floor(this.posX);
            int by = (int) Math.floor(this.posY - 0.04);
            int bz = (int) Math.floor(this.posZ);
            if (this.worldObj.getBlock(bx, by, bz).getMaterial().isLiquid()
                    || this.worldObj.getBlock(bx, by, bz).isOpaqueCube()) {
                this.setDead();
            }
        }
    }

    @Override
    protected void fadeIfBeyondRadius() {}

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        float age = (this.particleAge + partialTicks) / (float) this.particleMaxAge;
        float alphaSave = this.particleAlpha;
        this.particleAlpha *= Math.max(0.0f, 1.0f - age * age);

        // A square billboard is intentionally used here instead of renderStreak:
        // the 4x4 sprite stays pixel/block-like and no longer looks like a line.
        renderBillboard(tes, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY,
                this.particleScale, this.particleScale, this.roll);
        this.particleAlpha = alphaSave;
    }
}
