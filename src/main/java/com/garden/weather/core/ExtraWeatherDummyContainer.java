package com.garden.weather.core;

import cpw.mods.fml.common.DummyModContainer;
import cpw.mods.fml.common.ModMetadata;
import cpw.mods.fml.common.versioning.ArtifactVersion;

import java.util.Collections;
import java.util.List;

/** Контейнер coremod-части: сам мод грузится обычным @Mod-классом. */
public class ExtraWeatherDummyContainer extends DummyModContainer {
    public ExtraWeatherDummyContainer() {
        super(new ModMetadata());
        ModMetadata meta = getMetadata();
        meta.modId = "particlerain.core";
        meta.name = "ExtraWeather Core";
        meta.version = "0.0.4";
    }

    @Override
    public List<ArtifactVersion> getDependencies() {
        return Collections.emptyList();
    }
}
