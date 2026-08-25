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
import com.garden.weather.client.render.WeatherTextures;
import com.garden.weather.client.wind.WindField;
import com.garden.weather.particle.marker.FogMarker;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Low sand-coloured haze that follows the desert surface and wind. */
@SideOnly(Side.CLIENT)
public final class SandFogFX extends WeatherParticle implements FogMarker {
    private final double layerHeight;
    private final boolean grounded;

    public SandFogFX(World world, double x, double y, double z) {
        this(world, x, y, z, 0.05, true);
    }

    public SandFogFX(World world, double x, double y, double z, double layerHeight) {
        this(world, x, y, z, layerHeight, false);
    }

    public SandFogFX(World world, double x, double y, double z,
            double layerHeight, boolean grounded) {
        // Sand haze is a soft volume layer, not a full-size ground-fog tile.
        // Keep the quad large enough to overlap, but avoid visible block-like
        // sheets when several layers are viewed together.
        super(world, x, y, z, (float) Math.max(3.0,
                Math.min(5.0, ModConfig.GroundFog.size * 0.6)));
        this.layerHeight = layerHeight;
        this.grounded = grounded;
        // Distant desert layers are an emitter volume, not world objects.
        // A finite lifetime lets the emitter replace stale layers after the
        // player moves instead of exhausting the fog budget permanently.
        this.particleMaxAge = grounded ? 30000 : 240;
        float sun = world.getSunBrightness(1.0f);
        float density = world.isThundering() ? 1.0f : (sun > 0.55f ? 0.55f : 0.80f);
        this.targetAlpha = (grounded ? 0.24f
                : 0.14f + world.rand.nextFloat() * 0.16f) * density;
        float[] wind = WindField.wind(x, z, (float) (ModConfig.Sand.windStrength
                * ModConfig.Sand.windMultiplier));
        this.motionX = wind[0];
        this.motionZ = wind[1];
        this.motionY = 0.0;
        // Sand haze uses the reference ground-fog sprite in every layer.
        // The large general fog sprite becomes a dark rectangular sheet when
        // rendered horizontally in the 1.7.10 atlas.
        this.setUv(DynamicAtlas.frame("ground_fog"));
        this.particleIcon = WeatherTextures.groundFog;
        setSurfaceColor(world, (int) x, (int) z);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.isDead) return;
        if (this.grounded) {
            int surface = this.worldObj.getPrecipitationHeight((int) this.posX, (int) this.posZ);
            this.posY = surface + layerHeight;
            this.prevPosY = this.posY;
            if (this.worldObj.getBlock((int) this.posX, surface - 1, (int) this.posZ)
                    .getMaterial().isLiquid()) {
                this.fadingOut = true;
            }
        }
    }

    @Override
    protected void fadeIfBeyondRadius() {
        if (this.grounded) {
            super.fadeIfBeyondRadius();
            return;
        }
        // Distant cloud layers are deliberately outside the particle emitter
        // radius; keep them alive until they drift back or expire naturally.
        double dx = this.posX - com.garden.weather.client.camera.ClientCamera.x;
        double dz = this.posZ - com.garden.weather.client.camera.ClientCamera.z;
        double radius = Math.max(ModConfig.particleRadius * 8.0, 160.0);
        if (dx * dx + dz * dz > radius * radius) this.setDead();
    }

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        float roll = this.particleAge * 0.002f;
        if (this.grounded) {
            renderFlat(tes, partialTicks, this.particleScale, this.particleScale, roll);
        } else {
            // Sand haze is a horizontal sheet parallel to the terrain, not a
            // camera-facing vertical billboard.
            renderFlat(tes, partialTicks, this.particleScale, this.particleScale, roll);
        }
    }

    private void setSurfaceColor(World world, int x, int z) {
        int surface = Math.max(1, world.getPrecipitationHeight(x, z) - 1);
        Block block = world.getBlock(x, surface, z);
        int color = block.getMapColor(world.getBlockMetadata(x, surface, z)).colorValue;
        this.particleRed = ((color >>> 16) & 0xFF) / 255.0f;
        this.particleGreen = ((color >>> 8) & 0xFF) / 255.0f;
        this.particleBlue = (color & 0xFF) / 255.0f;
    }
}
