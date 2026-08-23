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
import com.garden.weather.client.effects.ClientStuff;
import com.garden.weather.client.render.DynamicAtlas;
import com.garden.weather.client.effects.ParticleManager;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Потёк воды на стекле/листве: вертикальная полоска, стекающая по грани блока. */
@SideOnly(Side.CLIENT)
public class StreakFX extends WeatherParticle {
    private final int dirX;
    private final int dirZ;

    public StreakFX(World world, double x, double y, double z, int dirX, int dirZ) {
        super(world, x, y, z, 0.5f);
        this.dirX = dirX != 0 ? Integer.signum(dirX) : 0;
        this.dirZ = dirZ != 0 ? Integer.signum(dirZ) : 0;
        this.particleMaxAge = 60;
        this.motionY = 0.0;
        this.motionX = 0.0;
        this.motionZ = 0.0;
        this.setUv(DynamicAtlas.frame("streak"));
        int tint = ClientStuff.getWaterTintARGB(world, x, z);
        this.particleRed = ((tint >>> 16) & 0xFF) / 255.0f;
        this.particleGreen = ((tint >>> 8) & 0xFF) / 255.0f;
        this.particleBlue = (tint & 0xFF) / 255.0f;
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.particleAge++ >= this.particleMaxAge) {
            dripAndDie();
            return;
        }
        // мерцающая гравитация, как в оригинале
        if (this.worldObj.rand.nextBoolean() && this.particleAge % 10 == 0) {
            this.motionY = -this.worldObj.rand.nextDouble() / 10.0;
        }
        this.posY += this.motionY;

        int bx = (int) this.posX + this.dirX;
        int bz = (int) this.posZ + this.dirZ;
        Block facing = this.worldObj.getBlock(bx, (int) this.posY, bz);
        Block at = this.worldObj.getBlock((int) this.posX, (int) this.posY, (int) this.posZ);
        boolean solid = facing.isOpaqueCube()
                || facing instanceof net.minecraft.block.BlockGlass
                || facing instanceof net.minecraft.block.BlockLeavesBase;
        if (!solid || at.isOpaqueCube()) {
            dripAndDie();
        }
    }

    private void dripAndDie() {
        this.worldObj.spawnParticle("dripWater", this.posX, this.posY, this.posZ, 0, 0, 0);
        this.motionY = 0;
        this.setDead();
    }

    @Override
    protected void fadeIfBeyondRadius() {}

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        // потёк на грани блока: квад 0.4×1.2 блока (портретная пропорция текстуры)
        this.posY += 0.0; // смещение уже учтено позицией
        renderFlatVertical(tes, partialTicks, 0.2f, 0.6f);
    }

    private void renderFlatVertical(Tessellator tes, float partialTicks, float w, float h) {
        double cy = relY(partialTicks) + 0.25;
        double cx = relX(partialTicks) - this.dirX * 0.06;
        double cz = relZ(partialTicks) - this.dirZ * 0.06;
        float u0 = uv[0], u1 = uv[2], v0 = uv[3], v1 = uv[1];
        color(tes);
        // двусторонний квад в плоскости грани
        tes.addVertexWithUV(cx - w, cy - h, cz - w, u0, v1);
        tes.addVertexWithUV(cx - w, cy + h, cz - w, u1, v1);
        tes.addVertexWithUV(cx + w, cy + h, cz + w, u1, v0);
        tes.addVertexWithUV(cx + w, cy - h, cz + w, u0, v0);

        tes.addVertexWithUV(cx + w, cy - h, cz + w, u0, v1);
        tes.addVertexWithUV(cx + w, cy + h, cz + w, u1, v1);
        tes.addVertexWithUV(cx - w, cy + h, cz - w, u1, v0);
        tes.addVertexWithUV(cx - w, cy - h, cz - w, u0, v0);
    }
}
