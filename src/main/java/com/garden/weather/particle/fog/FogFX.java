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
import com.garden.weather.client.render.DynamicAtlas;
import com.garden.weather.client.effects.ParticleManager;
import com.garden.weather.particle.marker.FogMarker;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Туман вокруг игрока в дождь, цвет — затемнённый цвет тумана биома. */
@SideOnly(Side.CLIENT)
public class FogFX extends WeatherParticle implements FogMarker {
    private float sizeScale;

    public FogFX(World world, double x, double y, double z) {
        // Reference FogParticle uses a visible cloud quad, not a sub-pixel
        // sprite whose size is divided by its distance from the camera.
        super(world, x, y, z, (float) (Math.max(0.8, ModConfig.Fog.size * 2.0)
                * (0.65 + world.rand.nextDouble() * 0.70)));
        this.particleMaxAge = ModConfig.particleRadius * 5;
        this.targetAlpha = 0.045f + world.rand.nextFloat() * 0.105f;
        this.motionY = 0.0;
        // лёгкий снос в общем направлении поля ветра
        float[] w = com.garden.weather.client.wind.WindField.wind(
                x, z, (float) (ModConfig.Fog.gravity / 3.0 * ModConfig.Fog.windMultiplier));
        this.motionX = w[0];
        this.motionZ = w[1];
        this.setUv(DynamicAtlas.frame("fog"));
        setSandColor(world, (int) x, (int) z);
        updateScale();
    }

    private void setSandColor(World world, int x, int z) {
        int surface = Math.max(1, world.getPrecipitationHeight(x, z) - 1);
        Block block = world.getBlock(x, surface, z);
        int color = block.getMapColor(world.getBlockMetadata(x, surface, z)).colorValue;
        float r = ((color >>> 16) & 0xFF) / 255.0f;
        float g = ((color >>> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        // Keep the surface tint, but lift it toward neutral white so the
        // dither reads as translucent dust rather than yellow pixels.
        this.particleRed = 0.65f + r * 0.25f;
        this.particleGreen = 0.65f + g * 0.25f;
        this.particleBlue = 0.65f + b * 0.25f;
    }

    private void updateScale() {
        double dx = this.posX - ClientCamera.x;
        double dy = this.posY - ClientCamera.y;
        double dz = this.posZ - ClientCamera.z;
        double dist = Math.max(1.0, Math.sqrt(dx * dx + dy * dy + dz * dz));
        // Keep the volumetric sprite readable at its spawn distance. Depth is
        // supplied by the alpha texture and overlapping fog particles.
        this.sizeScale = this.particleScale;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.isDead) return;
        updateScale();
        // при движении вниз в блок — гаснем
        if (this.motionY < 0.0
                && this.worldObj.getBlock((int) this.posX, (int) (this.posY - 0.5), (int) this.posZ).isOpaqueCube()) {
            this.fadingOut = true;
        }
    }

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        float scale = Math.max(0.1f, this.sizeScale);
        float fade = Math.min(1.0f, this.particleAge / 40.0f);
        float alphaSave = this.particleAlpha;
        this.particleAlpha *= fade;
        renderBillboard(tes, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY, scale, scale, 0.0f);
        this.particleAlpha = alphaSave;
    }
}
