package com.garden.weather.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;

public class WeatherSettingsTest {

    private static final int MIN = 0;
    private static final int MAX = 100;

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
