package com.garden.weather.client.weather;

import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.client.command.ParticleRainCommand;
import com.garden.weather.client.compat.SereneSeasonsCompat;
import com.garden.weather.client.debug.DebugProbe;
import com.garden.weather.client.debug.ParticleTraceDatabase;
import com.garden.weather.client.debug.TraceFlushing;
import com.garden.weather.client.debug.profiling.ProfiledSubsystem;
import com.garden.weather.client.debug.profiling.WeatherProfiler;
import com.garden.weather.client.events.ClientTickAdapter;
import com.garden.weather.client.events.VanillaWeatherControl;
import com.garden.weather.client.events.WeatherHooks;
import com.garden.weather.client.render.DynamicAtlas;
import com.garden.weather.client.weather.fog.SandstormFog;
import com.garden.weather.client.weather.fog.WeatherFog;
import com.garden.weather.client.weather.fog.LowlandFog;
import com.garden.weather.client.weather.fog.SandstormState;
import com.garden.weather.client.weather.glass.GlassWeather;
import com.garden.weather.client.weather.glass.GlassWeatherRenderer;
import com.garden.weather.client.render.stage.WorldRenderStages;
import com.garden.weather.client.weather.spawn.PrecipitationSampler;
import com.garden.weather.client.weather.spawn.SandEmitter;
import com.garden.weather.client.weather.system.CameraTracking;
import com.garden.weather.client.weather.system.ParticleSimulation;
import com.garden.weather.client.weather.system.ParticleStepLaunch;
import com.garden.weather.client.weather.system.ParticleTickBarrier;
import com.garden.weather.client.weather.system.RainSounds;
import com.garden.weather.client.weather.system.WaterEntrySplashes;
import com.garden.weather.client.weather.system.WindSimulation;
import com.garden.weather.client.wind.ClientWindSync;
import com.garden.weather.client.wind.WindField;
import com.garden.weather.client.world.ChunkPresence;
import com.garden.weather.client.world.WorldReadiness;
import com.garden.weather.client.world.climate.BiomeTraits;
import com.garden.weather.client.world.snapshot.WorldSnapshot;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleReach;
import com.garden.weather.particle.render.WeatherSprites;
import com.garden.weather.particle.system.ParticleRenderer;
import com.garden.weather.particle.system.ParticleSystem;
import com.garden.weather.particle.system.ParticleWorker;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Composition root of the client weather: the only place that creates the
 * objects, wires their dependencies and registers them on the event buses.
 */
@SideOnly(Side.CLIENT)
public final class WeatherModule {

    private static final String TRACE_DIRECTORY = "particlerain";

    private final WeatherSettings settings;
    private final WeatherProfiler profiler;
    private final ChunkPresence presence = new ChunkPresence();
    private final BiomeTraits traits = new BiomeTraits();
    private final ClientCamera camera = new ClientCamera();
    private final WorldRenderStages stages = new WorldRenderStages();
    private final WindField wind;
    private final SereneSeasonsCompat seasons;
    private final ParticleTraceDatabase traces;
    private final WorldSnapshot snapshot;
    private final ParticleSystem particles;
    private final ParticleEnvironment env;
    private final SandstormState sandstorm;
    private final WeatherFog fog;
    private final LowlandFog lowlands;
    private final GlassWeather glass;
    private final GlassWeatherRenderer glassRenderer;
    private final RainSounds rainSounds;

    public WeatherModule(WeatherSettings settings, ClientWindSync serverWind) {
        Minecraft mc = Minecraft.getMinecraft();
        this.wind = new WindField(camera, serverWind);
        ParticleReach reach = new ParticleReach(settings);
        this.settings = settings;
        this.profiler = new WeatherProfiler(settings);
        this.seasons = new SereneSeasonsCompat(settings);
        this.traces = new ParticleTraceDatabase(new File(mc.mcDataDir, TRACE_DIRECTORY));
        this.snapshot = new WorldSnapshot(presence, traits, seasons, reach::worldReadBlocks);
        this.particles = new ParticleSystem(
                new ParticleWorker(settings, profiler.section("worker.particles"),
                        profiler.section("tick.particleWait")),
                settings, camera, wind);
        WeatherSprites sprites = new WeatherSprites(
                DynamicAtlas.build(mc.getResourceManager(), mc.getTextureManager()));
        this.env = new ParticleEnvironment(snapshot, particles, presence,
                new ParticleEnvironment.Services(settings, reach, camera, wind, sprites, traces));
        this.sandstorm = new SandstormState(snapshot, settings);
        this.fog = new WeatherFog(snapshot, settings, sandstorm);
        this.lowlands = new LowlandFog(snapshot, settings, stages, seasons);
        this.glass = new GlassWeather(presence, snapshot, traits, settings, wind);
        this.glassRenderer = new GlassWeatherRenderer(glass, sprites.snowFlakes(), settings, stages);
        this.rainSounds = new RainSounds(snapshot, traits, settings, glass);
    }

    public void install() {
        WeatherHooks.install(new VanillaWeatherControl(settings, seasons), stages);
        WeatherClient client = new WeatherClient(
                new WeatherGate(new WorldReadiness(presence), seasons), subsystems(), profiler,
                snapshot, traits);

        // TickEvent and FMLNetworkEvent live on the FML bus in 1.7.10.
        FMLCommonHandler.instance().bus().register(new ClientTickAdapter(client));
        FMLCommonHandler.instance().bus().register(new ParticleTickBarrier(particles));
        MinecraftForge.EVENT_BUS.register(presence);
        FMLCommonHandler.instance().bus().register(stages);
        ParticleRenderer particleRenderer = new ParticleRenderer(particles, profiler.render, stages);
        stages.add(lowlands);
        MinecraftForge.EVENT_BUS.register(lowlands);
        stages.add(particleRenderer);
        stages.add(glassRenderer);
        MinecraftForge.EVENT_BUS.register(particleRenderer);
        MinecraftForge.EVENT_BUS.register(glassRenderer);
        MinecraftForge.EVENT_BUS.register(rainSounds);
        MinecraftForge.EVENT_BUS.register(new SandstormFog(sandstorm, profiler.fog));
        MinecraftForge.EVENT_BUS.register(fog);
        new ParticleRainCommand(particles, traces, wind, profiler).register();
    }

    /**
     * Tick order matters: the snapshot is updated first, particles move
     * before new ones are spawned.
     */
    private List<WeatherSubsystem> subsystems() {
        List<WeatherSubsystem> list = new ArrayList<WeatherSubsystem>();
        list.add(snapshot);
        list.add(new CameraTracking(camera));
        list.add(new WindSimulation(wind));
        list.add(new ParticleSimulation(particles, env));
        list.add(new WaterEntrySplashes(env, presence));
        list.add(new PrecipitationSampler(env, traits));
        list.add(new SandEmitter(env, traits));
        list.add(sandstorm);
        list.add(fog);
        list.add(lowlands);
        list.add(glass);
        list.add(rainSounds);
        list.add(new TraceFlushing(traces));
        list.add(new DebugProbe(particles, settings));
        list.add(new ParticleStepLaunch(particles));
        List<WeatherSubsystem> profiled = new ArrayList<WeatherSubsystem>(list.size());
        for (WeatherSubsystem subsystem : list) {
            profiled.add(new ProfiledSubsystem(subsystem, profiler));
        }
        return profiled;
    }
}
