package com.garden.weather.client.render;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import com.garden.weather.ExtraWeather;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.IIcon;
import net.minecraftforge.client.event.TextureStitchEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Иконки погодных частиц регистрируются в блок-атласе через TextureStitchEvent.Pre
 * (проверенный в 1.7.10 путь — EffectRenderer рендерит слой 1 из атласа блоков).
 */
@SideOnly(Side.CLIENT)
public class WeatherTextures {
    public static IIcon snow;
    public static IIcon dust;
    public static IIcon fog;
    public static IIcon groundFog;
    public static IIcon streak;
    public static final IIcon[] ripples = new IIcon[8];

    @SubscribeEvent
    public void onTextureStitch(TextureStitchEvent.Pre event) {
        if (event.map.getTextureType() != 0) return;
        String ns = ExtraWeather.MODID + ":";
        // weather_rain не регистрируется: лента 16x256 без .mcmeta в 1.7.10
        // падает с "broken aspect ratio" и молча подменяется на missingno;
        // дождь берёт кадр "streak" из динамического атласа (см. RainFX)
        snow = event.map.registerIcon(ns + "weather_snow");
        dust = event.map.registerIcon(ns + "weather_dust");
        fog = event.map.registerIcon(ns + "weather_fog");
        groundFog = event.map.registerIcon(ns + "weather_ground_fog");
        streak = event.map.registerIcon(ns + "weather_streak");
        for (int i = 0; i < ripples.length; i++) {
            ripples[i] = event.map.registerIcon(ns + "weather_ripple" + i);
        }
        System.out.println("[ExtraWeather] weather icons stitched into blocks atlas");
    }
}
