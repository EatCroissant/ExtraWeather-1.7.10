package com.garden.weather.particle.dust;

import com.garden.weather.particle.*;
import com.garden.weather.particle.atmospheric.*;
import com.garden.weather.particle.dust.*;
import com.garden.weather.particle.fog.*;
import com.garden.weather.particle.marker.*;
import com.garden.weather.particle.rain.*;
import com.garden.weather.particle.snow.*;
import com.garden.weather.particle.water.*;

import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Small desert dust mote with a stable visual size independent of old config files. */
@SideOnly(Side.CLIENT)
public final class DesertDustMoteFX extends DustMoteFX {
    public DesertDustMoteFX(World world, double x, double y, double z) {
        super(world, x, y, z);
        // WeatherParticle renders +/- particleScale, so this is a 0.20-0.40
        // block quad and cannot inherit a stale Sand.moteSize value.
        this.particleScale = 0.10f + world.rand.nextFloat() * 0.10f;
    }
}
