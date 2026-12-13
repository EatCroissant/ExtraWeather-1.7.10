package com.garden.weather.particle.system;

import com.garden.weather.client.debug.profiling.TimingSection;
import com.garden.weather.client.render.stage.BeforeTranslucentRenderer;
import com.garden.weather.client.render.stage.WorldRenderStages;
import com.garden.weather.particle.Particle;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.TessellatorSink;
import com.garden.weather.particle.render.TextureLayer;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Draws the particle system: vanilla EffectRenderer in 1.7.10 cannot use a
 * custom texture. One tessellator batch per texture layer; translucent, no
 * face culling.
 *
 * Particles are drawn before translucent terrain so glass and water blend over
 * the weather behind them. The solid part of each particle is then written to
 * depth only, so glass behind a raindrop does not paint over it. Without the
 * translucent stage hook everything is drawn in RenderWorldLast as before.
 */
@SideOnly(Side.CLIENT)
public final class ParticleRenderer implements BeforeTranslucentRenderer {

    /** Weather alpha test: anything above one 8-bit step is drawn. */
    private static final float WEATHER_ALPHA_CUTOFF = 1.0f / 255.0f;
    /** Vanilla alpha test restored afterwards. */
    private static final float VANILLA_ALPHA_CUTOFF = 0.1f;
    private static final float WHITE = 1.0f;
    /** Fragments this opaque cover what translucent terrain draws behind them. */
    private static final float DEPTH_ALPHA_CUTOFF = 0.3f;

    private final ParticleSystem particles;
    private final TimingSection timing;
    private final TessellatorSink sink = new TessellatorSink(Tessellator.instance);
    private final WorldRenderStages stages;

    public ParticleRenderer(ParticleSystem particles, TimingSection timing, WorldRenderStages stages) {
        this.particles = particles;
        this.timing = timing;
        this.stages = stages;
    }

    @Override
    public void renderBeforeTranslucent(float partialTicks) {
        timing.begin();
        try {
            render(partialTicks, true);
        } finally {
            timing.end();
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (stages.beforeTranslucentRan()) return;
        timing.begin();
        try {
            render(event.partialTicks, false);
        } finally {
            timing.end();
        }
    }

    private void render(float partialTicks, boolean writeDepth) {
        List<Particle> live = particles.live();
        if (live.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        Entity camera = mc.renderViewEntity;
        if (camera == null || mc.theWorld == null || mc.isGamePaused()) return;

        RenderFrame frame = new RenderFrame(camera, partialTicks);
        QuadWriter quads = new QuadWriter(sink, frame);

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(false);
        GL11.glAlphaFunc(GL11.GL_GREATER, WEATHER_ALPHA_CUTOFF);
        GL11.glDisable(GL11.GL_CULL_FACE);
        // Vanilla turns the lightmap off before the translucent stage; without it
        // each quad's brightness is ignored and rain glows at night.
        mc.entityRenderer.enableLightmap(partialTicks);
        try {
            for (TextureLayer layer : TextureLayer.values()) {
                drawLayer(mc, live, layer, frame, quads);
            }
            if (writeDepth) {
                GL11.glColorMask(false, false, false, false);
                GL11.glDepthMask(true);
                GL11.glAlphaFunc(GL11.GL_GREATER, DEPTH_ALPHA_CUTOFF);
                for (TextureLayer layer : TextureLayer.values()) {
                    drawLayer(mc, live, layer, frame, quads);
                }
            }
        } finally {
            mc.entityRenderer.disableLightmap(partialTicks);
            GL11.glColorMask(true, true, true, true);
            GL11.glAlphaFunc(GL11.GL_GREATER, VANILLA_ALPHA_CUTOFF);
            GL11.glDepthMask(true);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_CULL_FACE);
            // The last particle colour must not leak into entity rendering.
            GL11.glColor4f(WHITE, WHITE, WHITE, WHITE);
        }
    }

    private static void drawLayer(Minecraft mc, List<Particle> live, TextureLayer layer,
            RenderFrame frame, QuadWriter quads) {
        Tessellator tessellator = Tessellator.instance;
        boolean started = false;
        for (int i = 0, n = live.size(); i < n; i++) {
            Particle particle = live.get(i);
            if (particle.isDead() || particle.textureLayer() != layer) continue;
            if (!started) {
                mc.getTextureManager().bindTexture(layer.texture());
                tessellator.startDrawingQuads();
                started = true;
            }
            particle.render(frame, quads);
        }
        if (started) tessellator.draw();
    }
}
