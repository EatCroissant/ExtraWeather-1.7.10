package com.garden.weather.client.effects;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import com.garden.weather.particle.WeatherParticle;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import org.lwjgl.opengl.GL11;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Собственный рендер погодных частиц: EffectRenderer 1.7.10 не поддерживает
 * кастомные текстуры, поэтому тикаем и рисуем список сами в RenderWorldLast.
 */
@SideOnly(Side.CLIENT)
public class ParticleManager {
    private static final List<WeatherParticle> PARTICLES = new ArrayList<WeatherParticle>();
    // частицы, заспавненные из onUpdate других частиц (дождь -> рябь/всплеск),
    // добавляются после итерации, иначе ConcurrentModificationException
    private static final List<WeatherParticle> PENDING = new ArrayList<WeatherParticle>();
    private static boolean ticking;
    private static int debugTimer;
    private static int debugRenderedDynamic;
    private static int debugRenderedBlocks;
    private static boolean loggedRenderLive;

    public static void add(WeatherParticle fx) {
        if (ticking) {
            PENDING.add(fx);
        } else {
            PARTICLES.add(fx);
        }
    }

    public static int size() {
        return PARTICLES.size();
    }

    public static void tick() {
        if (!PENDING.isEmpty()) {
            PARTICLES.addAll(PENDING);
            PENDING.clear();
        }
        if (PARTICLES.isEmpty()) return;
        ticking = true;
        try {
            Iterator<WeatherParticle> it = PARTICLES.iterator();
            while (it.hasNext()) {
                WeatherParticle fx = it.next();
                fx.onUpdate();
                if (fx.isDead) {
                    it.remove();
                }
            }
        } finally {
            ticking = false;
        }
    }

    public static void clear() {
        PARTICLES.clear();
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (!loggedRenderLive) {
            loggedRenderLive = true;
            System.out.println("[ExtraWeather] RenderWorldLast handler live, particles="
                    + PARTICLES.size());
        }
        if (PARTICLES.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.renderViewEntity;
        if (view == null || mc.theWorld == null) return;

        float partialTicks = event.partialTicks;
        EntityFX.interpPosX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks;
        EntityFX.interpPosY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks;
        EntityFX.interpPosZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks;

        float rotX = ActiveRenderInfo.rotationX;
        float rotXZ = ActiveRenderInfo.rotationXZ;
        float rotZ = ActiveRenderInfo.rotationZ;
        float rotYZ = ActiveRenderInfo.rotationYZ;
        float rotXY = ActiveRenderInfo.rotationXY;

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(false);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.003921569F);
        // квады погоды двусторонние: гарантированная видимость с любого угла
        GL11.glDisable(GL11.GL_CULL_FACE);

        renderPass(mc, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY, false);
        renderPass(mc, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY, true);
        logDebug();

        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_CULL_FACE);
    }

    private static void renderPass(Minecraft mc, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY, boolean blockAtlas) {
        Tessellator tes = Tessellator.instance;
        boolean any = false;
        int rendered = 0;
        for (WeatherParticle fx : PARTICLES) {
            if (fx.usesBlockAtlas() != blockAtlas || fx.isDead) continue;
            if (!any) {
                mc.getTextureManager().bindTexture(
                        blockAtlas ? TextureMap.locationBlocksTexture : DynamicAtlas.LOCATION);
                tes.startDrawingQuads();
                any = true;
            }
            fx.renderParticle(tes, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY);
            rendered++;
        }
        if (any) {
            tes.draw();
        }
        if (blockAtlas) debugRenderedBlocks += rendered;
        else debugRenderedDynamic += rendered;
    }

    /** Раз в ~50 кадров — живая ли спавн- и рендер-цепочка. */
    private static void logDebug() {
        if (++debugTimer < 50) return;
        debugTimer = 0;
        System.out.println("[ExtraWeather] alive=" + PARTICLES.size()
                + " rendered/dyn=" + debugRenderedDynamic / 100
                + " rendered/blocks=" + debugRenderedBlocks / 100);
        debugRenderedDynamic = 0;
        debugRenderedBlocks = 0;
    }
}
