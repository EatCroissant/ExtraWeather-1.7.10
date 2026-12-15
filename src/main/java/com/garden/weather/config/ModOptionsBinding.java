package com.garden.weather.config;

import com.garden.modoptions.BooleanOption;
import com.garden.modoptions.DoubleOption;
import com.garden.modoptions.EnumOption;
import com.garden.modoptions.IntegerOption;
import com.garden.modoptions.ModOptionsStyle;
import com.garden.modoptions.OptionRegistry;
import com.garden.modoptions.OptionScope;
import com.garden.weather.config.WeatherSettings.GroundFog.Lowlands;
import net.minecraft.client.resources.I18n;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.function.Consumer;

/**
 * The in-game options screen (ModOptions library): one entry per editable
 * setting. A change is applied to {@link WeatherSettings} on the main
 * thread and saved at once.
 */
@SideOnly(Side.CLIENT)
public final class ModOptionsBinding {

    /** Options group; the legacy mod id keeps existing option files valid. */
    private static final String GROUP = "particlerain";
    private static final String LANG_PREFIX = "modoptions.";

    private static final IntRange PERCENT = new IntRange(0, 100, 5);
    private static final IntRange GLASS_DENSITY = new IntRange(0, WeatherSettings.Rain.MAX_GLASS_DENSITY, 5);
    private static final IntRange FOG_PERCENT = new IntRange(0, 200, 5);
    private static final IntRange RADIUS = new IntRange(8, 128, 2);
    private static final IntRange PARTICLE_LIMIT = new IntRange(100, 5000, 100);
    private static final IntRange SPLASHES = new IntRange(0, 10, 1);
    private static final DoubleRange FOG_SIZE = new DoubleRange(1.0, 16.0, 0.5);
    private static final DoubleRange RAIN_GRAVITY = new DoubleRange(0.1, 3.0, 0.1);
    private static final DoubleRange RAIN_SIZE = new DoubleRange(0.5, 4.0, 0.1);
    private static final DoubleRange SNOW_SIZE = new DoubleRange(0.1, 2.0, 0.1);
    private static final DoubleRange WIND_MULTIPLIER = new DoubleRange(0.0, 3.0, 0.1);

    private final ModConfig config;
    private final WeatherSettings s;
    private final Runnable glassChanged;

    /** @param glassChanged applies a new glass look (opacity, ornament) to the chunk meshes */
    public ModOptionsBinding(ModConfig config, Runnable glassChanged) {
        this.config = config;
        this.s = config.settings();
        this.glassChanged = glassChanged;
    }

    public void register() {
        bool("rain.grainTransparency", s.rain().grainTransparency, v -> s.rain().grainTransparency = v);
        integer("rain.density", s.rain().density, PERCENT, v -> s.rain().density = v);
        integer("rain.glassDensity", s.rain().glassDensity, GLASS_DENSITY, v -> s.rain().glassDensity = v);
        bool("rain.wetBlocks", s.rain().wetBlocks, v -> s.rain().wetBlocks = v);
        integer("rain.opacity", s.rain().opacity, PERCENT, v -> s.rain().opacity = v);
        glassOpacity();
        bool("glass.ornament", s.glass().ornament, v -> {
            s.glass().ornament = v;
            glassChanged.run();
        });
        bool("general.doGroundFogParticles", s.doGroundFogParticles, v -> s.doGroundFogParticles = v);
        lowlands();
        integer("groundfog.upperHeight", s.groundFog().upperHeight, new IntRange(6, 48, 2),
                v -> s.groundFog().upperHeight = v);
        integer("groundfog.upperDensity", s.groundFog().upperDensity, PERCENT, v -> s.groundFog().upperDensity = v);
        bool("groundfog.distant", s.groundFog().distant, v -> s.groundFog().distant = v);
        integer("groundfog.density", s.groundFog().density, FOG_PERCENT, v -> s.groundFog().density = v);
        integer("fog.density", s.fog().density, PERCENT, v -> s.fog().density = v);
        decimal("groundfog.size", s.groundFog().size, FOG_SIZE, v -> s.groundFog().size = v);
        integer("general.particleRadius", s.particleRadius, RADIUS, v -> s.particleRadius = v);
        integer("general.maxParticleAmount", s.maxParticleAmount, PARTICLE_LIMIT, v -> s.maxParticleAmount = v);
        bool("general.biomeTint", s.biomeTint, v -> s.biomeTint = v);
        integer("general.tintMix", s.tintMix, PERCENT, v -> s.tintMix = v);
        decimal("rain.gravity", s.rain().gravity, RAIN_GRAVITY, v -> s.rain().gravity = v);
        integer("rain.splashDensity", s.rain().splashDensity, SPLASHES, v -> s.rain().splashDensity = v);
        decimal("rain.size", s.rain().size, RAIN_SIZE, v -> s.rain().size = v);
        integer("snow.density", s.snow().density, PERCENT, v -> s.snow().density = v);
        integer("snow.opacity", s.snow().opacity, PERCENT, v -> s.snow().opacity = v);
        decimal("snow.size", s.snow().size, SNOW_SIZE, v -> s.snow().size = v);
        integer("sand.density", s.sand().density, PERCENT, v -> s.sand().density = v);
        decimal("sand.windMultiplier", s.sand().windMultiplier, WIND_MULTIPLIER, v -> s.sand().windMultiplier = v);
        // Keep the library layout setting with the mod's complete option set.
        // A separate "modoptions" entry made the navigation look as if the
        // weather settings disappeared when that entry was selected.
        bool("general.compactOptions", s.compactOptions, v -> {
            s.compactOptions = v;
            ModOptionsStyle.compactLayout = v;
        });
        ModOptionsStyle.compactLayout = s.compactOptions;
    }

    private void lowlands() {
        String key = "groundfog.lowlands";
        class Label {
            final Lowlands mode;
            Label(Lowlands mode) { this.mode = mode; }
            public String toString() { return I18n.format(LANG_PREFIX + key + "." + mode.name()); }
        }
        Label[] modes = new Label[Lowlands.values().length];
        for (Lowlands mode : Lowlands.values()) modes[mode.ordinal()] = new Label(mode);
        final EnumOption<?>[] option = new EnumOption<?>[1];
        option[0] = new EnumOption<Label>(key, LANG_PREFIX + key, modes, s.groundFog().lowlands.ordinal(),
                OptionScope.CLIENT, () -> changed(v -> s.groundFog().lowlands = v, ((Label) option[0].get()).mode));
        OptionRegistry.register(GROUP, option[0]);
    }

    private void glassOpacity() {
        String key = "glass.opacity";
        GlassOpacity[] modes = GlassOpacity.values();
        final EnumOption<?>[] option = new EnumOption<?>[1];
        option[0] = new EnumOption<GlassOpacity>(key, LANG_PREFIX + key, modes, s.glass().opacity.ordinal(),
                OptionScope.CLIENT, () -> changed(v -> {
                    s.glass().opacity = v;
                    glassChanged.run();
                }, (GlassOpacity) option[0].get()));
        OptionRegistry.register(GROUP, option[0]);
    }

    private void bool(String key, boolean value, Consumer<Boolean> apply) {
        final BooleanOption[] option = new BooleanOption[1];
        option[0] = new BooleanOption(key, LANG_PREFIX + key, value, OptionScope.CLIENT,
                () -> changed(apply, option[0].get()));
        OptionRegistry.register(GROUP, option[0]);
    }

    private void integer(String key, int value, IntRange range, Consumer<Integer> apply) {
        final IntegerOption[] option = new IntegerOption[1];
        option[0] = new IntegerOption(key, LANG_PREFIX + key, value, range.min, range.max, range.step,
                OptionScope.CLIENT, () -> changed(apply, option[0].get()));
        OptionRegistry.register(GROUP, option[0]);
    }

    private void decimal(String key, double value, DoubleRange range, Consumer<Double> apply) {
        final DoubleOption[] option = new DoubleOption[1];
        option[0] = new DoubleOption(key, LANG_PREFIX + key, value, range.min, range.max, range.step,
                OptionScope.CLIENT, () -> changed(apply, option[0].get()));
        OptionRegistry.register(GROUP, option[0]);
    }

    private <T> void changed(Consumer<T> apply, T value) {
        apply.accept(value);
        config.save();
    }

    private static final class IntRange {
        final int min, max, step;

        IntRange(int min, int max, int step) {
            this.min = min;
            this.max = max;
            this.step = step;
        }
    }

    private static final class DoubleRange {
        final double min, max, step;

        DoubleRange(double min, double max, double step) {
            this.min = min;
            this.max = max;
            this.step = step;
        }
    }
}
