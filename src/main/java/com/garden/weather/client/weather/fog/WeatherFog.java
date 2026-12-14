package com.garden.weather.client.weather.fog;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.block.material.Material;
import net.minecraft.potion.Potion;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import org.lwjgl.opengl.GL11;

/** Adjust scene fog after Dynamic Surroundings has supplied its colour and range. */
public final class WeatherFog implements WeatherSubsystem {
    private final WorldView view;
    private final WeatherSettings settings;
    private final SandstormState sand;
    private final boolean dynamic = Loader.isModLoaded("dsurround");
    private float altitude, mist;
    private float light = -1f;

    public WeatherFog(WorldView view, WeatherSettings settings, SandstormState sand) {
        this.view = view;
        this.settings = settings;
        this.sand = sand;
    }

    public String name() { return "weatherFog"; }

    public void reset() { altitude = mist = 0f; light = -1f; }

    public void tick(TickContext ctx) {
        int x = (int) Math.floor(ctx.view().posX);
        int z = (int) Math.floor(ctx.view().posZ);
        int surface = view.surface(x, z);
        float height = (float) (ctx.view().posY - surface);
        boolean outside = view.isKnown(x, z) && surface >= 0 && height >= 0;
        float high = outside ? Math.min(1f, Math.max(0f, (height - 8f) / 40f)) : 0f;
        float target = 0f;
        if (outside && height < 12f && !sand.isActive()) {
            PrecipitationType type = view.precipitation(x, z);
            if (type == PrecipitationType.RAIN || type == PrecipitationType.SNOW) {
                float density = settings.doSceneFog() ? settings.fog().density() : 0f;
                if (settings.doGroundFogParticles() && view.isLiquidSurface(x, z)
                        && surface <= settings.groundFog().spawnHeight()
                        && surface >= settings.groundFog().spawnHeight() - 4) {
                    density = Math.max(density, settings.groundFog().density());
                }
                float rain = settings.alwaysRaining() ? 1f : ctx.world().getRainStrength(1f);
                target = rain * Math.min(1f, density / 25f) * (1f - height / 12f);
            }
        }
        altitude += (high - altitude) * 0.12f;
        mist += (target - mist) * 0.15f;
        light = ctx.world().getSunBrightness(1f);
    }

    private boolean air(EntityViewRenderEvent event) {
        return event.block != null && event.block.getMaterial() == Material.air && !event.entity.isPotionActive(Potion.blindness);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void color(EntityViewRenderEvent.FogColors event) {
        if (!dynamic || light < 0f || !air(event) || event.entity.isPotionActive(Potion.nightVision)) return;
        float peak = Math.max(event.red, Math.max(event.green, event.blue));
        float limit = 0.12f + light * 0.72f;
        if (peak <= limit) return;
        float scale = limit / peak;
        event.red *= scale;
        event.green *= scale;
        event.blue *= scale;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void range(EntityViewRenderEvent.RenderFogEvent event) {
        if (event.fogMode < 0 || sand.isActive() || !air(event)) return;
        float high = dynamic ? altitude : 0f;
        if (high + mist < 0.001f || GL11.glGetInteger(GL11.GL_FOG_MODE) != GL11.GL_LINEAR) return;
        float start = GL11.glGetFloat(GL11.GL_FOG_START);
        float end = GL11.glGetFloat(GL11.GL_FOG_END);
        if (end <= start) return;
        float far = event.farPlaneDistance;
        // Stretch the transition at height without pushing the horizon beyond loaded terrain.
        end += high * Math.max(0f, far - end);
        start += high * Math.max(0f, far * 0.35f - start);
        GL11.glFogf(GL11.GL_FOG_START, start - mist * Math.max(0f, start - 2f));
        GL11.glFogf(GL11.GL_FOG_END, end);
    }
}
