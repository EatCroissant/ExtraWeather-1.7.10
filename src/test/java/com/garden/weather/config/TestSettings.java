package com.garden.weather.config;

/** Builds {@link WeatherSettings} for tests; the fields are package-private. */
public final class TestSettings {

    private TestSettings() {
    }

    public static WeatherSettings withRadius(int radius) {
        WeatherSettings settings = new WeatherSettings();
        setRadius(settings, radius);
        return settings;
    }

    public static void setRadius(WeatherSettings settings, int radius) {
        settings.particleRadius = radius;
    }
}
