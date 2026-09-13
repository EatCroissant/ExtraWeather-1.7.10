package com.garden.weather.client.events;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import com.garden.weather.ModConfig;
import com.garden.weather.client.compat.SereneSeasonsCompat;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Хуки, вызываемые ASM-трансформером из EntityRenderer.renderRainSnow.
 * Возвращаемое имя метода/дескриптор нельзя менять без правки трансформера.
 */
@SideOnly(Side.CLIENT)
public final class WeatherHooks {
    private static int soundTimer;

    /**
     * Вызывается в начале renderRainSnow. true — пропустить ванильный рендер/звук дождя.
     * Если renderVanillaWeather включён, ваниль остаётся как есть (в 1.7.10 звук и рендер
     * живут в одном методе, разделить их точечно нельзя без полноценных миксинов).
     */
    private static boolean loggedOnce;

    public static boolean onRenderRain() {
        if (!loggedOnce) {
            loggedOnce = true;
            System.out.println("[ExtraWeather] onRenderRain hook is live (renderVanillaWeather="
                    + ModConfig.renderVanillaWeather + ")");
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (!SereneSeasonsCompat.isWeatherReady(mc.theWorld)) return true;
        if (ModConfig.renderVanillaWeather) return false;
        if (!ModConfig.tickVanillaWeather) {
            tickRainSounds();
        }
        return true;
    }

    /**
     * Called at the start of EntityRenderer.addRainParticles().
     * Vanilla 1.7.10 spawns its blue rain-impact particles here, independently
     * from renderRainSnow(). Returning true suppresses that whole vanilla impact
     * path so only RainFX-created splashes/ripples remain visible.
     */
    public static boolean onAddRainParticles() {
        if (!SereneSeasonsCompat.isWeatherReady(Minecraft.getMinecraft().theWorld)) return true;
        return !ModConfig.tickVanillaWeather;
    }

    /** Реплика звуковой части tickRain из 1.20-версии с кастомными звуками биома. */
    private static void tickRainSounds() {
        Minecraft mc = Minecraft.getMinecraft();
        WorldClient level = mc.theWorld;
        EntityPlayer player = mc.thePlayer;
        if (level == null || player == null) return;
        float strength = level.getRainStrength(1.0f);
        if (strength <= 0.0f) return;

        Random random = new Random();
        int px = (int) player.posX;
        int py = (int) player.posY;
        int pz = (int) player.posZ;
        int foundX = 0;
        int foundY = 0;
        int foundZ = 0;
        boolean found = false;
        int probes = (int) (100.0f * strength * strength);
        for (int i = 0; i < probes; i++) {
            int dx = random.nextInt(21) - 10;
            int dz = random.nextInt(21) - 10;
            int top = level.getPrecipitationHeight(px + dx, pz + dz);
            if (top > 0 && top <= py + 10 && top >= py - 10) {
                foundX = px + dx;
                foundY = top - 1;
                foundZ = pz + dz;
                found = true;
            }
        }
        if (found && random.nextInt(3) < soundTimer++) {
            soundTimer = 0;
            boolean above = foundY > py + 1;
            String sound = getBiomeSound(level, foundX, foundY, foundZ, above);
            if (sound != null) {
                level.playSound(foundX + 0.5, foundY + 0.5, foundZ + 0.5, sound,
                        above ? 0.1f : 0.2f, above ? 0.5f : 1.0f, false);
            }
        }
    }

    public static String getBiomeSound(WorldClient level, int x, int y, int z, boolean above) {
        net.minecraft.world.biome.BiomeGenBase biome = level.getBiomeGenForCoords(x, z);
        if (biome.canSpawnLightningBolt() || biome.getEnableSnow()) {
            if (WeatherParticleSpawner.isSnowBiome(level, x, y, z)) {
                if (!ModConfig.doSnowSounds) return null;
                return above ? "particlerain:weather.snow.above" : "particlerain:weather.snow";
            }
            if (!ModConfig.doRainSounds) return null;
            // В 1.7.10 нет отдельного rain.above — громкость/питч выше берут на себя коэффициенты.
            return "ambient.weather.rain";
        }
        if (ModConfig.doSandSounds
                && WeatherParticleSpawner.doesThisBlockHaveDustBlowing(level, x, y, z)) {
            return above ? "particlerain:weather.sandstorm.above" : "particlerain:weather.sandstorm";
        }
        return null;
    }

    private WeatherHooks() {}
}
