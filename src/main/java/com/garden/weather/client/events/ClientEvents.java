package com.garden.weather.client.events;

import com.garden.weather.ExtraWeather;
import com.garden.weather.ModConfig;
import com.garden.weather.client.camera.*;
import com.garden.weather.client.compat.SereneSeasonsCompat;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class ClientEvents {

  private static int probeTimer;
  private static long clientTick;
  private static int traceFlushTimer;
  private static boolean cloudsBeforeStorm;
  private static boolean cloudsSettingSaved;

  @SubscribeEvent
  public void onClientTick(TickEvent.ClientTickEvent event) {
    if (event.phase != TickEvent.Phase.END) return;
    net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
    com.garden.weather.particle.WeatherParticle.setDebugTick(clientTick++);
    if (mc.isGamePaused()) return;
    ClientCamera.update(mc.renderViewEntity);
    WindField.tick();
    ParticleManager.tick();
    WaterEntryEffects.tick(mc.theWorld, mc.renderViewEntity);
    boolean weatherReady = SereneSeasonsCompat.isWeatherReady(mc.theWorld);
    boolean desertActive = weatherReady
      && DesertWeatherSpawner.isActive(mc.theWorld, mc.renderViewEntity);
    if (weatherReady) {
      WeatherParticleSpawner.update(!desertActive);
    } else {
      // No precipitation is safer than rendering the default season before
      // the server's real Serene Seasons state reaches this client.
      ParticleManager.clear();
      WeatherParticleSpawner.resetPositionTracking();
    }
    if (weatherReady && desertActive) {
      DesertWeatherSpawner.update(mc.theWorld, mc.renderViewEntity);
    } else {
      DesertWeatherSpawner.resetPositionTracking();
    }
    if (++traceFlushTimer >= 20) {
      traceFlushTimer = 0;
      ParticleTraceDatabase.flush();
    }
    // зонд раз в 5 секунд: спавн-цепочка жива независимо от рендера
    if (mc.theWorld != null && ++probeTimer >= 100) {
      probeTimer = 0;
      System.out.println(
        "[ExtraWeather] tick-probe alive=" +
          ParticleManager.size() +
          " total=" +
          ExtraWeather.particleCount +
          " raining=" +
          mc.theWorld.isRaining()
      );
      System.out.println("[ExtraWeather] particle-groups " + ParticleManager.debugSummary());
      System.out.println(
        "[ExtraWeather] particle-paths" + com.garden.weather.particle.WeatherParticle.debugSnapshot(8)
      );
    }
  }

  @SubscribeEvent
  public void onLoggingIn(cpw.mods.fml.common.network.FMLNetworkEvent.ClientConnectedToServerEvent event) {
    SereneSeasonsCompat.reset();
    ParticleTraceDatabase.flush();
    WeatherParticleSpawner.resetPositionTracking();
    DesertWeatherSpawner.resetPositionTracking();
    ExtraWeather.particleCount = 0;
    ExtraWeather.rainCount = 0;
    ExtraWeather.snowCount = 0;
    ExtraWeather.sandCount = 0;
    ExtraWeather.fogCount = 0;
    ParticleManager.clear();
    WaterEntryEffects.reset();
  }

  /** World fog for a sandstorm: this fades geometry by distance like vanilla fog. */
  @SubscribeEvent
  public void onFogDensity(EntityViewRenderEvent.FogDensity event) {
    if (!isSandstorm()) return;
    Minecraft mc = Minecraft.getMinecraft();
    float rainStrength = mc.theWorld.getRainStrength(1.0f);
    boolean hardStorm = mc.theWorld.isThundering() || rainStrength > 0.75f;
    float sun = mc.theWorld.getSunBrightness(1.0f);
    // A calm daytime desert stays readable; the storm and night retain
    // enough depth fog to make the weather feel volumetric.
    event.density = hardStorm ? 0.022f : sun > 0.55f ? 0.009f : 0.014f;
    event.setCanceled(true);
  }

  /**
   * Designer-style fog shaping: linear start/end gives a more readable dust wall
   * than a simple alpha fade, especially in a flat desert silhouette.
   */
  @SubscribeEvent
  public void onRenderFog(EntityViewRenderEvent.RenderFogEvent event) {
    if (!isSandstorm()) return;
    float far = event.farPlaneDistance;
    Minecraft mc = Minecraft.getMinecraft();
    boolean hardStorm = mc.theWorld.isThundering() || mc.theWorld.getRainStrength(1.0f) > 0.75f;
    float sun = mc.theWorld.getSunBrightness(1.0f);
    GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
    float start = hardStorm ? 0.08f : sun > 0.55f ? 0.14f : 0.09f;
    float end = hardStorm ? 0.42f : sun > 0.55f ? 0.48f : 0.36f;
    GL11.glFogf(GL11.GL_FOG_START, Math.max(2.0f, far * start));
    GL11.glFogf(GL11.GL_FOG_END, Math.max(18.0f, far * end));
  }

  @SubscribeEvent
  public void onFogColors(EntityViewRenderEvent.FogColors event) {
    if (!isSandstorm()) return;
    Minecraft mc = Minecraft.getMinecraft();
    Entity view = mc.renderViewEntity;
    float[] tint = sampleSandTint(mc, view);
    float sun = 0.35f + mc.theWorld.getSunBrightness(1.0f) * 0.65f;
    // Keep a dusty neutral tint that follows the local sand and daylight.
    event.red = tint[0] * sun;
    event.green = tint[1] * sun;
    event.blue = tint[2] * sun;
  }

  private static float[] sampleSandTint(Minecraft mc, Entity view) {
    if (mc == null || mc.theWorld == null || view == null) {
      return new float[] { 0.56f, 0.53f, 0.46f };
    }
    int x = (int) Math.floor(view.posX);
    int z = (int) Math.floor(view.posZ);
    int surface = Math.max(1, mc.theWorld.getPrecipitationHeight(x, z) - 1);
    Block block = mc.theWorld.getBlock(x, surface, z);
    int color = block.getMapColor(mc.theWorld.getBlockMetadata(x, surface, z)).colorValue;
    float r = ((color >>> 16) & 0xFF) / 255.0f;
    float g = ((color >>> 8) & 0xFF) / 255.0f;
    float b = (color & 0xFF) / 255.0f;
    return new float[] { 0.28f + r * 0.52f, 0.27f + g * 0.50f, 0.23f + b * 0.42f };
  }

  private static boolean isSandstorm() {
    Minecraft mc = Minecraft.getMinecraft();
    if (!SereneSeasonsCompat.isWeatherReady(mc.theWorld)) {
      restoreClouds(mc);
      return false;
    }
    if (mc.theWorld == null || mc.renderViewEntity == null || (!mc.theWorld.isRaining() && !ModConfig.alwaysRaining)) {
      restoreClouds(mc);
      return false;
    }
    boolean active = WeatherParticleSpawner.doesThisBlockHaveDustBlowing(
      mc.theWorld,
      (int) Math.floor(mc.renderViewEntity.posX),
      (int) Math.floor(mc.renderViewEntity.posY),
      (int) Math.floor(mc.renderViewEntity.posZ)
    );
    if (active) {
      if (!cloudsSettingSaved) {
        cloudsBeforeStorm = mc.gameSettings.clouds;
        cloudsSettingSaved = true;
      }
      mc.gameSettings.clouds = false;
    } else {
      restoreClouds(mc);
    }
    return active;
  }

  private static void restoreClouds(Minecraft mc) {
    if (cloudsSettingSaved) {
      mc.gameSettings.clouds = cloudsBeforeStorm;
      cloudsSettingSaved = false;
    }
  }
}
