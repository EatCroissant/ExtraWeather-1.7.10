package com.garden.weather.client.weather.fog;

import com.garden.weather.client.compat.SereneSeasonsCompat;
import com.garden.weather.client.render.stage.BeforeTranslucentRenderer;
import com.garden.weather.client.render.stage.WorldRenderStages;
import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.config.WeatherSettings.GroundFog.Lowlands;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;

/** World-anchored samples. Camera movement changes visibility, never the basin centres. */
public final class LowlandFog implements WeatherSubsystem, BeforeTranslucentRenderer {
    private static final int GRID = 24;
    private static final int COUNT = 49 + 16; // 7x7 ground samples, at most 4x4 upper samples.
    private final WorldView view;
    private final WeatherSettings settings;
    private final WorldRenderStages stages;
    private final LowlandPass pass = new LowlandPass();
    private final FloatBuffer volumes = BufferUtils.createFloatBuffer(COUNT * 4);
    private final int[] xs = new int[COUNT], ys = new int[COUNT], zs = new int[COUNT];
    private final float[] weights = new float[COUNT];
    private int count;
    private float strength;

    private final RainMist mist = new RainMist();
    private final SereneSeasonsCompat seasons;

    public LowlandFog(WorldView view, WeatherSettings settings, WorldRenderStages stages,
                      SereneSeasonsCompat seasons) {
        this.seasons = seasons;
        this.view = view;
        this.settings = settings;
        this.stages = stages;
        pass.prepare();
    }

    public String name() { return "lowlands"; }

    public void reset() {
        mist.reset();
        count = 0;
        strength = 0;
    }

    static int relief(int floor, int west, int east, int north, int south) {
        return Math.max(0, Math.max(Math.min(west, east), Math.min(north, south)) - floor);
    }

    static float weight(int depth, boolean liquid) {
        if (liquid) return 1f;
        return depth < 2 ? 0f : Math.min(1f, depth / 6f);
    }

    public void tick(TickContext ctx) {
        count = 0;
        if (!settings.doGroundFogParticles() || settings.groundFog().lowlands() == Lowlands.OFF
                || settings.groundFog().density() <= 0 || !ctx.world().provider.isSurfaceWorld()) {
            reset();
            return;
        }
        int x = (int) Math.floor(ctx.view().posX), z = (int) Math.floor(ctx.view().posZ);
        float rain = settings.alwaysRaining() ? 1f : ctx.world().getRainStrength(1f);
        float density = mist.tick(ctx.world().getWorldTime(), rain, seasons.seasonName(ctx.world()));
        float target = view.isKnown(x, z) && ctx.view().posY >= view.surface(x, z)
                ? density : 0f;
        strength += (target - strength) * 0.1f;
        if (strength < 0.001f) return;
        int gx = Math.floorDiv(x + GRID / 2, GRID) * GRID;
        int gz = Math.floorDiv(z + GRID / 2, GRID) * GRID;
        for (int i = gx - 72; i <= gx + 72; i += GRID) {
            for (int j = gz - 72; j <= gz + 72; j += GRID) {
                int y = view.surface(i, j);
                if (y < 0 || view.precipitation(i, j) != PrecipitationType.RAIN) continue;
                int depth = relief(y, view.surface(i - GRID, j), view.surface(i + GRID, j),
                        view.surface(i, j - GRID), view.surface(i, j + GRID));
                float weight = weight(depth, view.isLiquidSurface(i, j));
                if (weight > 0f) add(i, y, j, weight);
                // Every other grid point follows the local terrain, including ridges.
                if (settings.groundFog().upperDensity() > 0 && i % (2 * GRID) == 0 && j % (2 * GRID) == 0) {
                    add(i, y + settings.groundFog().upperHeight(), j,
                            -settings.groundFog().upperDensity() / 100f);
                }
            }
        }
    }

    private void add(int x, int y, int z, float weight) {
        xs[count] = x;
        ys[count] = y;
        zs[count] = z;
        weights[count++] = weight;
    }

    @SubscribeEvent
    public void last(RenderWorldLastEvent event) {
        if (!stages.beforeTranslucentRan()) renderBeforeTranslucent(event.partialTicks);
    }

    public void renderBeforeTranslucent(float t) {
        EntityLivingBase camera = Minecraft.getMinecraft().renderViewEntity;
        if (strength < 0.001f || camera == null || camera.isInsideOfMaterial(Material.water)
                || camera.isInsideOfMaterial(Material.lava)) return;
        double x = camera.lastTickPosX + t * (camera.posX - camera.lastTickPosX);
        double y = camera.lastTickPosY + t * (camera.posY - camera.lastTickPosY);
        double z = camera.lastTickPosZ + t * (camera.posZ - camera.lastTickPosZ);
        volumes.clear();
        for (int i = 0; i < count; i++) {
            float dx = (float) (xs[i] - x), dz = (float) (zs[i] - z);
            float fade = Math.min(1f, (84f * 84f - dx * dx - dz * dz) / (84f * 84f - 60f * 60f));
            if (fade > 0) volumes.put(dx).put((float) (ys[i] - y)).put(dz).put(weights[i] * fade);
        }
        volumes.flip();
        pass.draw(volumes, settings.groundFog().lowlands() == Lowlands.POOLS,
                strength * Math.min(3f, settings.groundFog().density() / 20f), mist.spread(),
                settings.groundFog().distant());
    }
}
