package com.garden.weather.particle.snow;

import com.garden.weather.particle.*;
import com.garden.weather.particle.atmospheric.*;
import com.garden.weather.particle.dust.*;
import com.garden.weather.particle.fog.*;
import com.garden.weather.particle.marker.*;
import com.garden.weather.particle.rain.*;
import com.garden.weather.particle.snow.*;
import com.garden.weather.particle.water.*;

import com.garden.weather.ModConfig;
import com.garden.weather.client.effects.ClientStuff;
import com.garden.weather.client.render.DynamicAtlas;
import com.garden.weather.client.wind.WindField;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class SnowFX extends WeatherParticle {
    public static final double FALL_SPEED = 0.06;
    private float roll;
    private final float spin;

    @Override
    protected WeatherKind weatherKind() {
        return WeatherKind.SNOW;
    }

    public SnowFX(World world, double x, double y, double z) {
        super(world, x, y, z, (float) ModConfig.Snow.size);
        // lifetime = particleRadius * 5, как в 1.20-оригинале
        // The old lifetime (radius * 5) ended after about four blocks of travel.
        // Give slow flakes enough time to reach the ground inside the render radius.
        this.particleMaxAge = (int) Math.ceil(ModConfig.particleRadius / FALL_SPEED) + 20;
        this.setUv(DynamicAtlas.frame("snow" + world.rand.nextInt(16)));
        this.targetAlpha = ModConfig.Snow.opacity / 100.0f;
        this.particleRed = this.particleGreen = this.particleBlue = 1.0f;
        this.motionY = -FALL_SPEED;
        boolean storm = world.isThundering();
        this.spin = (float) (ModConfig.Snow.rotationAmount
                * (storm ? ModConfig.Snow.stormRotationAmount : 1.0)
                * (world.rand.nextBoolean() ? 1 : -1));
        this.roll = world.rand.nextFloat() * (float) Math.PI * 2;
        this.particleRed = this.particleGreen = this.particleBlue = 1.0f;
    }

    @Override
    public void onUpdate() {
        // Move first. The center must cross the surface before the flake dies.
        this.motionY = -FALL_SPEED;
        super.onUpdate();
        if (this.isDead) return;
        this.roll += this.spin;

        int surface = this.worldObj.getPrecipitationHeight(
                (int) this.posX, (int) this.posZ);
        if (this.posY <= surface) {
            this.posY = surface;
            this.prevPosY = surface;
            this.setDead();
            return;
        }

        // до земли ≤7 блоков: плавно (×0.75/тик) подходим к терминальной −0.12 —
        // без резкого клампа и часового зависания над поверхностью; выше — разгон
        int bx = (int) this.posX;
        int bz = (int) this.posZ;
        int ground = 0;
        for (int dy = 1; dy <= 7; dy++) {
            if (this.worldObj.getBlock(bx, (int) this.posY - dy, bz).isOpaqueCube()) {
                ground = dy;
                break;
            }
        }
        if (ground > 0) {
            this.motionY = Math.max(-0.12f, (float) this.motionY * 0.75f);
        }

        // ветер из локального поля: у земли чуть сильнее — лёгкое колыхание при оседании
        float mag = (float) (ModConfig.Snow.gravity * (this.worldObj.isThundering()
                ? ModConfig.Snow.stormWindStrength : ModConfig.Snow.windStrength));
        if (ModConfig.yLevelWindAdjustment) {
            mag *= ClientStuff.yLevelWindAdjustment(this.posY);
        }
        float[] w = WindField.wind(this.posX, this.posZ, ground > 0 ? mag * 1.3f : mag);
        this.motionX = w[0];
        this.motionZ = w[1];

        Block at = this.worldObj.getBlock((int) this.posX, (int) this.posY, (int) this.posZ);
        if (at.isOpaqueCube()) {
            this.setDead();
            return;
        }
        // под прикрытием снежинка тает — гасим альфу
        Block above2 = this.worldObj.getBlock((int) this.posX, (int) (this.posY + 2.0), (int) this.posZ);
        if (above2.isOpaqueCube()) {
            this.particleAlpha = Math.min(this.particleAlpha, 0.1f);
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


    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        // квад 2×size блоков (~0.8 при size=0.4): хлопья маленькие, билборд
        // «ребром» не выглядит даже при горизонтальном взгляде
        renderBillboard(tes, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY,
                this.particleScale, this.particleScale, this.roll);
    }
}
