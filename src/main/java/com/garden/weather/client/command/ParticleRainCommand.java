package com.garden.weather.client.command;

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
import java.util.List;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.client.ClientCommandHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ParticleRainCommand extends CommandBase {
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
        if (args.length >= 1 && "wind".equalsIgnoreCase(args[0])) {
            processWind(sender, args);
            return;
        }
        if (args.length >= 2 && "get".equalsIgnoreCase(args[0])) {
            sender.addChatMessage(new ChatComponentText("db get " + args[1] + " = "
                    + ParticleTraceDatabase.get(args[1])));
            return;
        }
        if (args.length >= 3 && "set".equalsIgnoreCase(args[0])) {
            sender.addChatMessage(new ChatComponentText("db set " + args[1] + " = "
                    + ParticleTraceDatabase.set(args[1], args[2])));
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
                    + ParticleTraceDatabase.calc(args[1], bins)));
            return;
        }
        sender.addChatMessage(new ChatComponentText(
                "Weather particles: " + ExtraWeather.particleCount + ", fog: " + ExtraWeather.fogCount
                        + ". DB: /particlerain get file|rows, calc summary|distribution [bins], set enabled true|false"));
    }

    private void processWind(ICommandSender sender, String[] args) {
        if (args.length == 1 || "show".equalsIgnoreCase(args[1])) {
            sender.addChatMessage(new ChatComponentText("wind "
                    + WindField.experimentDescription()));
            return;
        }
        try {
            if ("natural".equalsIgnoreCase(args[1]) || "reset".equalsIgnoreCase(args[1])) {
                WindField.setNatural();
            } else if ("lead".equalsIgnoreCase(args[1]) && args.length >= 3) {
                WindField.setSpawnCompensation(Float.parseFloat(args[2]));
            } else if ("direct".equalsIgnoreCase(args[1]) && args.length >= 4) {
                WindField.setDirect(Float.parseFloat(args[2]), Float.parseFloat(args[3]));
            } else if ("vortex".equalsIgnoreCase(args[1]) && args.length >= 3) {
                WindField.setVortex(Float.parseFloat(args[2]));
            } else if ("pressure".equalsIgnoreCase(args[1]) && args.length >= 4) {
                WindField.setPressure(Float.parseFloat(args[2]), Float.parseFloat(args[3]));
            } else {
                sender.addChatMessage(new ChatComponentText(
                        "Usage: wind natural | lead <factor> | direct <degrees> <speed> | vortex <speed> | pressure <degrees> <speed>"));
                return;
            }
            sender.addChatMessage(new ChatComponentText("wind "
                    + WindField.experimentDescription()));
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
