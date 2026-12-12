package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.Entity;

/** Per-frame camera state: interpolated position and billboard axes. */
@SideOnly(Side.CLIENT)
public final class RenderFrame {

    private final float partialTicks;
    private final double cameraX, cameraY, cameraZ;
    final float rotX, rotXZ, rotZ, rotYZ, rotXY;

    public RenderFrame(Entity camera, float partialTicks) {
        this.partialTicks = partialTicks;
        this.cameraX = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partialTicks;
        this.cameraY = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partialTicks;
        this.cameraZ = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partialTicks;
        this.rotX = ActiveRenderInfo.rotationX;
        this.rotXZ = ActiveRenderInfo.rotationXZ;
        this.rotZ = ActiveRenderInfo.rotationZ;
        this.rotYZ = ActiveRenderInfo.rotationYZ;
        this.rotXY = ActiveRenderInfo.rotationXY;
    }

    public float partialTicks() {
        return partialTicks;
    }

    public double cameraX() {
        return cameraX;
    }

    public double cameraY() {
        return cameraY;
    }

    public double cameraZ() {
        return cameraZ;
    }
}
