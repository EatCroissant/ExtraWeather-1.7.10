package com.garden.weather.client.weather;

import com.garden.weather.client.world.WorldView;
import com.garden.weather.client.world.climate.PrecipitationType;

import net.minecraft.util.Vec3;
import net.minecraft.world.biome.BiomeGenBase;
import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class WindDrivenRainTest {
    @Test
    public void windFindsSkyBesideAnOverhang() {
        WorldView view = new Overhang(1, PrecipitationType.RAIN);
        Vec3 sky = WindDrivenRain.skyPoint(view, 1.2, 64.0, 0.5, 0.25, 0.0);

        assertNotNull(sky);
        assertTrue(sky.xCoord < 0.0 && sky.yCoord < 70.0);
        assertNull(WindDrivenRain.skyPoint(view, 1.2, 64.0, 0.5, -0.25, 0.0));
        assertNull(WindDrivenRain.skyPoint(view, 1.2, 64.0, 0.5, 0.0, 0.0));
    }

    @Test
    public void deepShelterAndNonRainColumnsRejectTheDrop() {
        assertNull(WindDrivenRain.skyPoint(new Overhang(5, PrecipitationType.RAIN), 1.25, 64, 0.5, 0.25, 0));
        assertNull(WindDrivenRain.skyPoint(new Overhang(1, PrecipitationType.SNOW), 1.25, 64, 0.5, 0.25, 0));
        assertNull(WindDrivenRain.skyPoint(new Overhang(1, PrecipitationType.NONE), 1.25, 64, 0.5, 0.25, 0));
    }

    private static final class Overhang implements WorldView {
        private final int width;
        private final PrecipitationType climate;

        Overhang(int width, PrecipitationType climate) {
            this.width = width;
            this.climate = climate;
        }

        @Override public int surface(int x, int z) {
            if (!isKnown(x, z)) return UNKNOWN_SURFACE;
            return x >= 1 - width ? 90 : 62;
        }

        @Override public PrecipitationType precipitation(int x, int z) { return climate; }
        @Override public boolean isKnown(int x, int z) { return climate != PrecipitationType.NONE; }
        @Override public BiomeGenBase biome(int x, int z) { return null; }
        @Override public int surfaceColor(int x, int z) { return NO_COLOR; }
        @Override public boolean isLiquidSurface(int x, int z) { return false; }
    }
}
