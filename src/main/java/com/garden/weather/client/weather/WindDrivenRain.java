package com.garden.weather.client.weather;

import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;

import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Checks a short path back from a sheltered drop to the sky on the client thread. */
public final class WindDrivenRain {
    private static final int MAX_RISE = 12;
    private static final double MAX_REACH = 4.0;

    private WindDrivenRain() {
    }

    public static float windStrength(WeatherSettings settings, boolean storm) {
        return (float) (settings.rain().gravity()
                * (storm ? settings.rain().stormWindStrength() : settings.rain().windStrength()));
    }

    public static boolean reachesSky(World world, WorldView view, double x, double y, double z,
            double slopeX, double slopeZ) {
        Vec3 sky = skyPoint(view, x, y, z, slopeX, slopeZ);
        return sky != null && sky.yCoord >= world.getPrecipitationHeight(
                MathHelper.floor_double(sky.xCoord), MathHelper.floor_double(sky.zCoord))
                && world.rayTraceBlocks(Vec3.createVectorHelper(x, y, z), sky, true) == null;
    }

    static Vec3 skyPoint(WorldView view, double x, double y, double z, double slopeX, double slopeZ) {
        if (y < 0.0 || slopeX == 0.0 && slopeZ == 0.0) return null;
        int startX = MathHelper.floor_double(x), startZ = MathHelper.floor_double(z);
        double reach = Math.hypot(slopeX, slopeZ);
        double maxRise = Math.min(MAX_RISE, MAX_REACH / reach);
        if (MathHelper.floor_double(x - slopeX * maxRise) == startX
                && MathHelper.floor_double(z - slopeZ * maxRise) == startZ) return null;
        // Check at sub-block intervals, including for winds that cross an entire column in one tick.
        double step = Math.min(1.0, 0.5 / reach);
        for (double rise = step; rise <= maxRise; rise += step) {
            double skyX = x - slopeX * rise, skyY = y + rise, skyZ = z - slopeZ * rise;
            int columnX = MathHelper.floor_double(skyX), columnZ = MathHelper.floor_double(skyZ);
            // A covered column can only be reached from a different one. Unknown columns cannot supply rain.
            if (columnX == startX && columnZ == startZ) continue;
            int surface = view.surface(columnX, columnZ);
            if (surface == WorldView.UNKNOWN_SURFACE) return null;
            if (skyY < surface) continue;
            return view.precipitation(columnX, columnZ) == PrecipitationType.RAIN
                    ? Vec3.createVectorHelper(skyX, skyY, skyZ) : null;
        }
        return null;
    }
}
