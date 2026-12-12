package com.garden.weather.client.command;

import com.garden.weather.ExtraWeather;
import com.garden.weather.client.debug.ParticleTraceDatabase;
import com.garden.weather.client.debug.profiling.WeatherProfiler;
import com.garden.weather.client.wind.WindField;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.ParticleSink;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.client.ClientCommandHandler;

import java.util.List;

@SideOnly(Side.CLIENT)
public class ParticleRainCommand extends CommandBase {

    private final ParticleSink particles;
    private final ParticleTraceDatabase traces;
    private final WindField wind;
    private final WeatherProfiler profiler;

    public ParticleRainCommand(ParticleSink particles, ParticleTraceDatabase traces, WindField wind,
            WeatherProfiler profiler) {
        this.particles = particles;
        this.traces = traces;
        this.wind = wind;
        this.profiler = profiler;
    }

    public void register() {
        ClientCommandHandler.instance.registerCommand(this);
    }

    @Override
    public String getCommandName() {
        return ExtraWeather.MODID;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/particlerain — показывает счётчики частиц";
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length >= 1 && "profile".equalsIgnoreCase(args[0])) {
            processProfile(sender, args);
            return;
        }
        if (args.length >= 1 && "wind".equalsIgnoreCase(args[0])) {
            processWind(sender, args);
            return;
        }
        if (args.length >= 2 && "get".equalsIgnoreCase(args[0])) {
            sender.addChatMessage(new ChatComponentText("db get " + args[1] + " = "
                    + traces.get(args[1])));
            return;
        }
        if (args.length >= 3 && "set".equalsIgnoreCase(args[0])) {
            sender.addChatMessage(new ChatComponentText("db set " + args[1] + " = "
                    + traces.set(args[1], args[2])));
            return;
        }
        if (args.length >= 2 && "calc".equalsIgnoreCase(args[0])) {
            int bins = 16;
            if (args.length >= 3) {
                try {
                    bins = Math.max(1, Integer.parseInt(args[2]));
                } catch (NumberFormatException e) {
                    sender.addChatMessage(new ChatComponentText("db calc: bins must be an integer"));
                    return;
                }
            }
            sender.addChatMessage(new ChatComponentText("db calc " + args[1] + " = "
                    + traces.calc(args[1], bins)));
            return;
        }
        sender.addChatMessage(new ChatComponentText(
                "Weather particles: " + particles.size() + ", fog: " + particles.count(ParticleKind.FOG)
                        + ". DB: /particlerain get file|rows, calc summary|distribution [bins], set enabled true|false; profile [on|off|config]"));
    }

    /** profile [on|off|config] — main-thread cost of the mod, report every 10 s in the log. */
    private void processProfile(ICommandSender sender, String[] args) {
        if (args.length >= 2) {
            if ("on".equalsIgnoreCase(args[1])) profiler.setOverride(Boolean.TRUE);
            else if ("off".equalsIgnoreCase(args[1])) profiler.setOverride(Boolean.FALSE);
            else if ("config".equalsIgnoreCase(args[1])) profiler.setOverride(null);
            else {
                sender.addChatMessage(new ChatComponentText("Usage: profile [on|off|config]"));
                return;
            }
        }
        sender.addChatMessage(new ChatComponentText("profiler " + (profiler.isEnabled() ? "on" : "off")));
        for (String line : profiler.lastReport().split("\n")) {
            sender.addChatMessage(new ChatComponentText(line));
        }
    }

    private void processWind(ICommandSender sender, String[] args) {
        if (args.length == 1 || "show".equalsIgnoreCase(args[1])) {
            sender.addChatMessage(new ChatComponentText("wind "
                    + wind.experimentDescription()));
            return;
        }
        try {
            if ("natural".equalsIgnoreCase(args[1]) || "reset".equalsIgnoreCase(args[1])) {
                wind.setNatural();
            } else if ("lead".equalsIgnoreCase(args[1]) && args.length >= 3) {
                wind.setSpawnCompensation(Float.parseFloat(args[2]));
            } else if ("direct".equalsIgnoreCase(args[1]) && args.length >= 4) {
                wind.setDirect(Float.parseFloat(args[2]), Float.parseFloat(args[3]));
            } else if ("vortex".equalsIgnoreCase(args[1]) && args.length >= 3) {
                wind.setVortex(Float.parseFloat(args[2]));
            } else if ("pressure".equalsIgnoreCase(args[1]) && args.length >= 4) {
                wind.setPressure(Float.parseFloat(args[2]), Float.parseFloat(args[3]));
            } else {
                sender.addChatMessage(new ChatComponentText(
                        "Usage: wind natural | lead <factor> | direct <degrees> <speed> | vortex <speed> | pressure <degrees> <speed>"));
                return;
            }
            sender.addChatMessage(new ChatComponentText("wind "
                    + wind.experimentDescription()));
        } catch (NumberFormatException e) {
            sender.addChatMessage(new ChatComponentText("wind: degrees and speed must be numbers"));
        }
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        return null;
    }
}
