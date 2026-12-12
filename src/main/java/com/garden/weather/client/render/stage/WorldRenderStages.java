package com.garden.weather.client.render.stage;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureMap;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * Render points inside {@code EntityRenderer.renderWorld}. The translucent
 * stage is reached through an ASM hook; when a renderer replaces that method
 * the hook never fires and {@link #beforeTranslucentRan()} stays false, so
 * renderers fall back to drawing everything in {@code RenderWorldLast}.
 */
@SideOnly(Side.CLIENT)
public final class WorldRenderStages {

    private final List<BeforeTranslucentRenderer> beforeTranslucent = new ArrayList<>();
    private boolean ranThisFrame;

    public void add(BeforeTranslucentRenderer renderer) {
        beforeTranslucent.add(renderer);
    }

    /**
     * Called from the render thread right before the translucent terrain pass.
     * The pass expects its own GL state and the block atlas, both restored here.
     */
    public void fireBeforeTranslucent(float partialTicks) {
        ranThisFrame = true;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        try {
            for (int i = 0, n = beforeTranslucent.size(); i < n; i++) {
                beforeTranslucent.get(i).renderBeforeTranslucent(partialTicks);
            }
        } finally {
            GL11.glPopAttrib();
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        }
    }

    /** True when this frame's translucent stage already drew the behind-glass layer. */
    public boolean beforeTranslucentRan() {
        return ranThisFrame;
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) ranThisFrame = false;
    }
}
