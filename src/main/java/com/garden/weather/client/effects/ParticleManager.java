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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    private static int densityCullTimer;
    private static int debugAddedSinceProbe;

    public static void add(WeatherParticle fx) {
        debugAddedSinceProbe++;
        if (ticking) {
            PENDING.add(fx);
        } else {
            PARTICLES.add(fx);
        }
    }

    public static int size() {
        return PARTICLES.size();
    }

    /** One cheap diagnostic pass used to compare particle pressure by wind sector. */
    public static String debugSummary() {
        int[] regions = new int[4];
        int[] denseRegions = new int[4];
        Map<String, Integer> types = new LinkedHashMap<String, Integer>();
        float[] wind = WindField.wind(ClientCamera.x, ClientCamera.z,
                (float) (com.garden.weather.ModConfig.Sand.windStrength
                        * com.garden.weather.ModConfig.Sand.windMultiplier));
        double windLength = Math.sqrt(wind[0] * wind[0] + wind[1] * wind[1]);
        double dirX = windLength > 0.0001 ? wind[0] / windLength : 1.0;
        double dirZ = windLength > 0.0001 ? wind[1] / windLength : 0.0;
        double sideX = -dirZ;
        double sideZ = dirX;
        double radius = Math.max(16.0, com.garden.weather.ModConfig.particleRadius);
        double radiusSq = radius * radius;

        for (WeatherParticle fx : PARTICLES) {
            if (fx.isDead) continue;
            String name = fx.getClass().getSimpleName();
            Integer previous = types.get(name);
            types.put(name, previous == null ? 1 : previous + 1);
            double dx = fx.posX - ClientCamera.x;
            double dz = fx.posZ - ClientCamera.z;
            if (dx * dx + dz * dz > radiusSq) continue;
            int sector = region(dx, dz, dirX, dirZ, sideX, sideZ);
            regions[sector]++;
            if (fx.isDenseFogParticle()) denseRegions[sector]++;
        }
        StringBuilder typeText = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Integer> entry : types.entrySet()) {
            if (!first) typeText.append(',');
            first = false;
            typeText.append(entry.getKey()).append('=').append(entry.getValue());
        }
        typeText.append('}');
        int spawned = debugAddedSinceProbe;
        debugAddedSinceProbe = 0;
        return "spawned=" + spawned
                + " alive=" + PARTICLES.size()
                + " sectors=" + formatCounts(regions)
                + " dense=" + formatCounts(denseRegions)
                + " types=" + typeText;
    }

    private static String formatCounts(int[] counts) {
        return "[wind-left=" + counts[0]
                + ",wind-right=" + counts[2]
                + ",lee-left=" + counts[1]
                + ",lee-right=" + counts[3] + "]";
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
                if (!fx.isDead && fx.shouldCullAfterFade()) {
                    fx.setDead();
                }
                if (fx.isDead) {
                    it.remove();
                }
            }
        } finally {
            ticking = false;
        }
        if (++densityCullTimer >= 2) {
            densityCullTimer = 0;
            cullDensestFogRegion();
        }
    }

    /** Remove a quarter of the fog-like particles from the densest quadrant. */
    private static void cullDensestFogRegion() {
        @SuppressWarnings("unchecked")
        List<WeatherParticle>[] regions = new List[] {
                new ArrayList<WeatherParticle>(), new ArrayList<WeatherParticle>(),
                new ArrayList<WeatherParticle>(), new ArrayList<WeatherParticle>()
        };
        float[] wind = WindField.wind(ClientCamera.x, ClientCamera.z,
                (float) (com.garden.weather.ModConfig.Sand.windStrength
                        * com.garden.weather.ModConfig.Sand.windMultiplier));
        double windLength = Math.sqrt(wind[0] * wind[0] + wind[1] * wind[1]);
        double dirX = windLength > 0.0001 ? wind[0] / windLength : 1.0;
        double dirZ = windLength > 0.0001 ? wind[1] / windLength : 0.0;
        double sideX = -dirZ;
        double sideZ = dirX;
        double radius = Math.max(16.0, com.garden.weather.ModConfig.particleRadius);
        double radiusSq = radius * radius;
        for (WeatherParticle fx : PARTICLES) {
            if (fx.isDead || !fx.isDenseFogParticle()) continue;
            double dx = fx.posX - ClientCamera.x;
            double dz = fx.posZ - ClientCamera.z;
            if (dx * dx + dz * dz > radiusSq) continue;
            regions[region(dx, dz, dirX, dirZ, sideX, sideZ)].add(fx);
        }

        int targetPerRegion = Math.max(24,
                com.garden.weather.ModConfig.maxParticleAmount / 8);
        Set<WeatherParticle> victims = new HashSet<WeatherParticle>();
        for (List<WeatherParticle> candidates : regions) {
            int remove = candidates.size() - targetPerRegion;
            if (remove <= 0) continue;
            Collections.sort(candidates, new Comparator<WeatherParticle>() {
                @Override
                public int compare(WeatherParticle left, WeatherParticle right) {
                    return Double.compare(score(right), score(left));
                }

                private double score(WeatherParticle fx) {
                    double dx = fx.posX - ClientCamera.x;
                    double dz = fx.posZ - ClientCamera.z;
                    return dx * dx + dz * dz + fx.particleAgeValue() * 0.25;
                }
            });
            for (int i = 0; i < remove; i++) {
                WeatherParticle victim = candidates.get(i);
                victim.setDead();
                victims.add(victim);
            }
        }
        if (!victims.isEmpty()) {
            Iterator<WeatherParticle> it = PARTICLES.iterator();
            while (it.hasNext()) {
                if (victims.contains(it.next())) it.remove();
            }
        }
    }

    private static int region(double dx, double dz,
            double dirX, double dirZ, double sideX, double sideZ) {
        double along = dx * dirX + dz * dirZ;
        double lateral = dx * sideX + dz * sideZ;
        return (along >= 0.0 ? 1 : 0) + (lateral >= 0.0 ? 2 : 0);
    }

    public static void clear() {
        for (WeatherParticle particle : PARTICLES) {
            particle.setDead();
        }
        for (WeatherParticle particle : PENDING) {
            particle.setDead();
        }
        PARTICLES.clear();
        PENDING.clear();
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
        if (mc.isGamePaused()) return;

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
        // Do not leak the last particle vertex color into entity rendering.
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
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
