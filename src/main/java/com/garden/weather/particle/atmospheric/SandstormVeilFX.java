package com.garden.weather.particle.atmospheric;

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
import com.garden.weather.client.render.DynamicAtlas;
import com.garden.weather.client.wind.WindField;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Airborne sandstorm veil: a soft billboarded dust layer around the player.
 * It closes the view a little without becoming a glowing night-time cloud.
 */
@SideOnly(Side.CLIENT)
public final class SandstormVeilFX extends WeatherParticle {

    @Override
    protected WeatherKind weatherKind() {
        return WeatherKind.SAND;
    }
    private final float rollSpeed;

    public SandstormVeilFX(World world, double x, double y, double z) {
        // The dithered fog mask is intentionally soft, so the airborne layer
        // needs a larger footprint than a normal dust mote to remain visible.
        super(world, x, y, z, 2.00f + world.rand.nextFloat() * 1.50f);
        this.particleMaxAge = 70 + world.rand.nextInt(50);
        float sun = world.getSunBrightness(1.0f);
        float density = world.isThundering() ? 1.0f : (sun > 0.55f ? 0.55f : 0.80f);
        this.targetAlpha = (0.15f + world.rand.nextFloat() * 0.08f) * density;
        this.motionY = (world.rand.nextDouble() - 0.5) * 0.01;
        float[] wind = WindField.wind(x, z, (float) (ModConfig.Sand.windStrength
                * ModConfig.Sand.windMultiplier * 0.70));
        this.motionX = wind[0];
        this.motionZ = wind[1];
        this.rollSpeed = 0.004f + world.rand.nextFloat() * 0.006f;
        this.setUv(DynamicAtlas.frame("fog"));
        setSurfaceColor(world, (int) Math.floor(x), (int) Math.floor(z));
    }

    @Override
    protected boolean shouldFadeOnBiomeChange() {
        return false;
    }

    @Override
    protected void fadeIfBeyondRadius() {
        double dx = this.posX - ClientCamera.x;
        double dy = this.posY - ClientCamera.y;
        double dz = this.posZ - ClientCamera.z;
        double radius = Math.max(64.0, ModConfig.particleRadius * 2.5);
        if (dx * dx + dy * dy + dz * dz > radius * radius) {
            this.fadingOut = true;
        }
    }

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        float t = distanceFactor(2.0f, Math.max(10.0f, ModConfig.particleRadius * 0.90f));
        float shade = lerp(0.96f, 0.34f, t);
        float alphaMul = lerp(0.96f, 0.55f, t);
        float sizeMul = lerp(1.14f, 0.92f, t);
        float red = this.particleRed;
        float green = this.particleGreen;
        float blue = this.particleBlue;
        float alpha = this.particleAlpha;
        this.particleRed *= shade;
        this.particleGreen *= shade;
        this.particleBlue *= shade;
        this.particleAlpha *= alphaMul;
        renderBillboard(tes, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY,
                this.particleScale * sizeMul, this.particleScale * sizeMul,
                this.particleAge * this.rollSpeed);
        this.particleRed = red;
        this.particleGreen = green;
        this.particleBlue = blue;
        this.particleAlpha = alpha;
    }

    private void setSurfaceColor(World world, int x, int z) {
        int surface = Math.max(1, world.getPrecipitationHeight(x, z) - 1);
        Block block = world.getBlock(x, surface, z);
        int color = block.getMapColor(world.getBlockMetadata(x, surface, z)).colorValue;
        float r = ((color >>> 16) & 0xFF) / 255.0f;
        float g = ((color >>> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        this.particleRed = 0.30f + r * 0.40f;
        this.particleGreen = 0.27f + g * 0.38f;
        this.particleBlue = 0.17f + b * 0.26f;
    }
}
