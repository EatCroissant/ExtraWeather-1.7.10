package com.garden.weather.config;

import net.minecraftforge.common.config.Configuration;

import java.io.File;

/**
 * The mod's configuration file and the {@link WeatherSettings} read from it.
 * Created once in pre-init and passed to the proxy; nothing reaches it
 * through a static field.
 */
public final class ModConfig {

    private final Configuration configuration;
    private final WeatherSettings settings = new WeatherSettings();

    public ModConfig(File file) {
        this.configuration = new Configuration(file);
    }

    /** Reads the file; keys missing from it are written back with their defaults. */
    public void load() {
        configuration.load();
        settings.loadAll(configuration);
        if (configuration.hasChanged()) configuration.save();
    }

    /** Writes the current values. Main thread. */
    public void save() {
        settings.saveAll(configuration);
        configuration.save();
    }

    public WeatherSettings settings() {
        return settings;
    }
}
