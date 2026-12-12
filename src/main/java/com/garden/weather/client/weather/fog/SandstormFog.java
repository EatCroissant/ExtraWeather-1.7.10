package com.garden.weather.client.weather.fog;

import com.garden.weather.client.debug.profiling.TimingSection;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import org.lwjgl.opengl.GL11;

/**
 * Applies {@link SandstormState} to the vanilla fog. Render thread, read-only:
 * all world sampling happens in the tick.
 */
@SideOnly(Side.CLIENT)
public final class SandstormFog {

    /** Sun brightness above which the desert counts as daytime. */
    private static final float DAY_SUN_BRIGHTNESS = 0.55f;

    /** Exponential density: a calm daytime desert stays readable, storm and night are thick. */
    private static final float DENSITY_STORM = 0.022f;
    private static final float DENSITY_DAY = 0.009f;
    private static final float DENSITY_NIGHT = 0.014f;

    /** Linear fog start and end as shares of the far plane. */
    private static final float START_STORM = 0.08f;
    private static final float START_DAY = 0.14f;
    private static final float START_NIGHT = 0.09f;
    private static final float END_STORM = 0.42f;
    private static final float END_DAY = 0.48f;
    private static final float END_NIGHT = 0.36f;
    /** Fog never starts or ends closer than this many blocks. */
    private static final float MIN_START = 2.0f;
    private static final float MIN_END = 18.0f;

    /**
     * Sky fog, in blocks. Vanilla draws the sky as a plane {@link #SKY_PLANE_HEIGHT}
     * blocks above the eye, so a fog that ends at a share of the far plane only
     * reaches it near the horizon: a sand band with clear blue sky right above.
     * Ending the sky fog this close tints the whole dome: at the zenith the plane
     * is SKY_PLANE_HEIGHT away, towards the horizon it is farther and fully fogged.
     */
    private static final float SKY_PLANE_HEIGHT = 16.0f;
    /** Storm: the plane is fully fogged straight up — a solid dust sky. */
    private static final float SKY_END_STORM = SKY_PLANE_HEIGHT;
    /** Calm day: a third of the fog colour at the zenith, full sand below ~20 degrees. */
    private static final float SKY_END_DAY = SKY_PLANE_HEIGHT * 3.0f;
    private static final float SKY_END_NIGHT = SKY_PLANE_HEIGHT * 2.0f;
    private static final float SKY_START = 0.0f;
    /** {@code RenderFogEvent.fogMode} below zero is the sky pass. */
    private static final int TERRAIN_FOG_MODE = 0;

    /** Fog colour = sand tint x (floor + sun x gain). */
    private static final float LIGHT_FLOOR = 0.35f;
    private static final float LIGHT_GAIN = 1.0f - LIGHT_FLOOR;

    private static final int RED = 0;
    private static final int GREEN = 1;
    private static final int BLUE = 2;

    /** Vanilla linear fog (EntityRenderer.setupFog), blended into at the storm edge. */
    private static final float VANILLA_START = 0.25f;
    private static final float VANILLA_END = 1.0f;
    private static final float VANILLA_SKY_END = 0.8f;

    private final SandstormState state;
    private final TimingSection timing;

    public SandstormFog(SandstormState state, TimingSection timing) {
        this.state = state;
        this.timing = timing;
    }

    /** Cancelled so that vanilla does not override the density. */
    @SubscribeEvent
    public void onFogDensity(EntityViewRenderEvent.FogDensity event) {
        if (!state.isActive()) return;
        timing.begin();
        event.density = pick(DENSITY_STORM, DENSITY_DAY, DENSITY_NIGHT);
        event.setCanceled(true);
        timing.end();
    }

    /** Linear start/end reads as a dust wall better than a plain alpha fade. */
    @SubscribeEvent
    public void onRenderFog(EntityViewRenderEvent.RenderFogEvent event) {
        if (!state.isActive()) return;
        timing.begin();
        GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
        float far = event.farPlaneDistance;
        float presence = state.presence();
        if (event.fogMode < TERRAIN_FOG_MODE) {
            GL11.glFogf(GL11.GL_FOG_START, SKY_START);
            GL11.glFogf(GL11.GL_FOG_END, lerp(far * VANILLA_SKY_END,
                    pick(SKY_END_STORM, SKY_END_DAY, SKY_END_NIGHT), presence));
            timing.end();
            return;
        }
        float start = Math.max(MIN_START, far * pick(START_STORM, START_DAY, START_NIGHT));
        float end = Math.max(MIN_END, far * pick(END_STORM, END_DAY, END_NIGHT));
        GL11.glFogf(GL11.GL_FOG_START, lerp(far * VANILLA_START, start, presence));
        GL11.glFogf(GL11.GL_FOG_END, lerp(far * VANILLA_END, end, presence));
        timing.end();
    }

    /** Dusty tint of the local sand, dimmed by daylight. */
    @SubscribeEvent
    public void onFogColors(EntityViewRenderEvent.FogColors event) {
        if (!state.isActive()) return;
        float light = LIGHT_FLOOR + state.sunBrightness() * LIGHT_GAIN;
        float presence = state.presence();
        event.red = lerp(event.red, state.tint(RED) * light, presence);
        event.green = lerp(event.green, state.tint(GREEN) * light, presence);
        event.blue = lerp(event.blue, state.tint(BLUE) * light, presence);
    }

    private static float lerp(float from, float to, float share) {
        return from + (to - from) * share;
    }

    private float pick(float storm, float day, float night) {
        if (state.isHardStorm()) return storm;
        return state.sunBrightness() > DAY_SUN_BRIGHTNESS ? day : night;
    }
}
