package com.garden.weather.server.wind;

import com.garden.weather.api.wind.WindApi;
import com.garden.weather.api.wind.WindSample;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;

import java.util.List;

/**
 * /wind info | set &lt;degrees&gt; &lt;speed&gt; | clear — operators look at and
 * fix the server wind of their dimension. Goes through {@link WindApi} like
 * any other mod would.
 */
public final class WindCommand extends CommandBase {

    private static final String NAME = "wind";
    private static final String USAGE = "/wind info | set <degrees> <speed> | clear";
    private static final int OPERATOR_LEVEL = 2;
    private static final double MAX_SPEED = 16.0;
    private static final String[] ACTIONS = { "info", "set", "clear" };

    @Override
    public String getCommandName() {
        return NAME;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return USAGE;
    }

    @Override
    public int getRequiredPermissionLevel() {
        return OPERATOR_LEVEL;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        World world = sender.getEntityWorld();
        String action = args.length == 0 ? ACTIONS[0] : args[0];
        if ("set".equals(action) && args.length == 3) {
            float degrees = (float) parseDouble(sender, args[1]);
            float speed = (float) parseDoubleBounded(sender, args[2], 0.0, MAX_SPEED);
            WindApi.setOverride(world, degrees, speed);
        } else if ("clear".equals(action) && args.length == 1) {
            WindApi.clearOverride(world);
        } else if (!"info".equals(action) || args.length > 1) {
            throw new WrongUsageException(USAGE);
        }
        ChunkCoordinates at = sender.getPlayerCoordinates();
        WindSample wind = WindApi.sample(world, at.posX, at.posZ);
        sender.addChatMessage(new ChatComponentText(String.format(
                "wind: %s, %.0f deg, speed %.2f",
                WindApi.isOverridden(world) ? "override" : "natural", wind.degrees(), wind.speed())));
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        return args.length == 1 ? getListOfStringsMatchingLastWord(args, ACTIONS) : null;
    }
}
