package com.garden.weather.particle.rain;

import com.garden.weather.particle.*;
import com.garden.weather.particle.atmospheric.*;
import com.garden.weather.particle.dust.*;
import com.garden.weather.particle.fog.*;
import com.garden.weather.particle.marker.*;
import com.garden.weather.particle.rain.*;
import com.garden.weather.particle.snow.*;
import com.garden.weather.particle.water.*;

import com.garden.weather.ModConfig;
import com.garden.weather.ExtraWeather;
import com.garden.weather.client.effects.ClientStuff;
import com.garden.weather.client.render.DynamicAtlas;
import com.garden.weather.client.effects.ParticleManager;
import com.garden.weather.client.effects.WeatherParticleSpawner;
import com.garden.weather.client.wind.WindField;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class RainFX extends WeatherParticle {
    private final float windX;
    private final float windZ;

    @Override
    protected WeatherKind weatherKind() {
        return WeatherKind.RAIN;
    }

    public RainFX(World world, double x, double y, double z) {
        super(world, x, y, z, (float) ModConfig.Rain.size);
        this.particleMaxAge = 400;
        this.targetAlpha = ModConfig.Rain.opacity / 100.0f;
        // полоса дождя рисуется кадром "streak" из динамического атласа:
        // лента weather_rain.png 16x256 без .mcmeta не сшивается в атлас блоков 1.7.10
        this.setUv(DynamicAtlas.frame("streak"));
        boolean storm = world.isThundering();
        // модуль как в 1.20-оригинале (gravity × windStrength), направление —
        // из локального поля ветра: согласованное по всей области вокруг игрока
        double wind = ModConfig.Rain.gravity
                * (storm ? ModConfig.Rain.stormWindStrength : ModConfig.Rain.windStrength);
        float[] w = WindField.wind(x, z, (float) wind);
        double wx = w[0];
        double wz = w[1];
        if (ModConfig.yLevelWindAdjustment) {
            float adj = ClientStuff.yLevelWindAdjustment(y);
            wx *= adj;
            wz *= adj;
        }
        this.windX = (float) wx;
        this.windZ = (float) wz;
        this.motionX = wx;
        this.motionZ = wz;
        this.motionY = -ModConfig.Rain.gravity;
        ClientStuff.applyWaterTint(this, world, x, z);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.isDead) return;

        // Do not early-return merely because terrain is close below the drop.
        // The old posY-2 opaque check swallowed the collision window: drops
        // became invisible and kept moving through the ground before splash()
        // could ever run. Impact detection below is now authoritative.

        int nx = (int) (this.posX + this.motionX);
        int ny = (int) (this.posY + this.motionY);
        int nz = (int) (this.posZ + this.motionZ);
        Block hit = this.worldObj.getBlock(nx, ny, nz);
        if (hit.getMaterial().isLiquid() || hit.isOpaqueCube()) {
            if (WeatherParticleSpawner.isSnowBiome(
                    (net.minecraft.client.multiplayer.WorldClient) this.worldObj, nx, ny, nz)) {
                this.setDead();
                return;
            }
            splash(nx, ny, nz, hit.getMaterial().isLiquid());
            this.setDead();
            return;
        }

        Block side = this.worldObj.getBlock(nx, (int) this.posY, nz);
        if (side.isOpaqueCube()) {
            if (ModConfig.doStreakParticles && isGlassOrLeaves(side)) {
                if (ModConfig.doSplashParticles) {
                    ParticleManager.add(new SplashFX(this.worldObj,
                            this.posX, this.posY, this.posZ));
                }
                ParticleManager.add(
                        new StreakFX(this.worldObj, nx + 0.5, this.posY, nz + 0.5,
                                nx - (int) this.posX, nz - (int) this.posZ));
            }
            this.setDead();
        }
    }

    @Override
    protected boolean shouldFadeOnBiomeChange() {
        return false;
    }

    @Override
    protected boolean despawnOutsideEmitter() {
        return true;
    }


    private boolean isGlassOrLeaves(Block block) {
        return block instanceof net.minecraft.block.BlockGlass
                || block instanceof net.minecraft.block.BlockLeavesBase
                || block.isOpaqueCube() && block.getMaterial() == Material.leaves;
    }

    private void splash(int x, int y, int z, boolean liquid) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;

        double dx = this.posX - mc.thePlayer.posX;
        double dz = this.posZ - mc.thePlayer.posZ;
        double visibleRadius = Math.max(8.0, ModConfig.particleRadius * 1.10);
        double distanceSq = dx * dx + dz * dz;
        if (distanceSq > visibleRadius * visibleRadius) {
            return;
        }

        double impactY = liquid ? liquidSurfaceY(x, y, z) + 0.012 : y + 1.01;

        if (liquid && ModConfig.doRippleParticles) {
            int n = Math.max(1, Math.min(4, ModConfig.Rain.splashDensity));
            for (int i = 0; i < n; i++) {
                if (ExtraWeather.particleCount >= ModConfig.maxParticleAmount) break;
                ParticleManager.add(new RippleFX(this.worldObj,
                        this.posX + this.rand.nextDouble() * 0.55 - 0.275,
                        impactY + 0.005,
                        this.posZ + this.rand.nextDouble() * 0.55 - 0.275));
            }
        }

        if (!ModConfig.doSplashParticles) return;

        // One impact creates a small crown of visible droplets. Keeping this
        // in our own renderer makes the splash independent from vanilla
        // addRainParticles(), which the coremod intentionally disables.
        double distance = Math.sqrt(distanceSq);
        float far = (float) Math.min(1.0, distance / visibleRadius);
        int base = liquid ? 4 : 5;
        int count = Math.max(2, Math.round(base - far * 1.5f));
        for (int i = 0; i < count; i++) {
            double ox = (this.rand.nextDouble() - 0.5) * 0.38;
            double oz = (this.rand.nextDouble() - 0.5) * 0.38;
            ParticleManager.add(new SplashFX(this.worldObj,
                    this.posX + ox,
                    impactY + this.rand.nextDouble() * 0.05,
                    this.posZ + oz,
                    this.windX,
                    this.windZ));
        }
    }

    /** Return the top face of the liquid column that stopped the drop. */
    private double liquidSurfaceY(int x, int y, int z) {
        int top = y;
        while (top < this.worldObj.getHeight() - 1
                && this.worldObj.getBlock(x, top + 1, z).getMaterial().isLiquid()) {
            top++;
        }
        return top + 1.0;
    }

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        // полоса вдоль падения; квад ~1.4×3.5 блока при size=2: аутентичная
        // текстура streak.png тонкая (3px из 16), шире растягивать нельзя
        renderStreak(tes, partialTicks, this.windX, -1.0f, this.windZ,
                0.35f * this.particleScale, 0.875f * this.particleScale);
    }
}
