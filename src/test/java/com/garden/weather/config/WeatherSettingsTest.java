package com.garden.weather.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;
import net.minecraftforge.common.config.Configuration;

public class WeatherSettingsTest {

    private static final int MIN = 0;
    private static final int MAX = 100;

    @Test
    public void fogLayersRoundTripAndClamp() {
        Configuration cfg = new Configuration();
        WeatherSettings.GroundFog fog = new WeatherSettings().groundFog();
        fog.lowlands = WeatherSettings.GroundFog.Lowlands.OFF;
        fog.upperHeight = 32;
        fog.upperDensity = 0;
        fog.distant = false;
        fog.save(cfg);
        WeatherSettings.GroundFog restored = new WeatherSettings().groundFog();
        restored.load(cfg);
        assertEquals(WeatherSettings.GroundFog.Lowlands.OFF, restored.lowlands());
        assertEquals(32, restored.upperHeight());
        assertEquals(0, restored.upperDensity());
        assertEquals(false, restored.distant());
        cfg.get("groundfog", "upperHeight", 18).set(-50);
        cfg.get("groundfog", "upperDensity", 45).set(300);
        restored.load(cfg);
        assertEquals(6, restored.upperHeight());
        assertEquals(100, restored.upperDensity());
    }

    @Test
    public void clampKeepsTheRange() {
        assertEquals(MIN, WeatherSettings.clamp(-5, MIN, MAX));
        assertEquals(MAX, WeatherSettings.clamp(500, MIN, MAX));
        assertEquals(42, WeatherSettings.clamp(42, MIN, MAX));
    }

    @Test
    public void everySectionExists() {
        WeatherSettings settings = new WeatherSettings();
        assertNotNull(settings.rain());
        assertNotNull(settings.snow());
        assertNotNull(settings.sand());
        assertNotNull(settings.shrub());
        assertNotNull(settings.fog());
        assertNotNull(settings.groundFog());
    }
}
