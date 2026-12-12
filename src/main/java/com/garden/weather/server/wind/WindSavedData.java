package com.garden.weather.server.wind;

import com.garden.weather.wind.WindState;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldSavedData;

/** The wind state of one dimension in its per-world storage (data/particlerain_wind.dat). */
public final class WindSavedData extends WorldSavedData {

    private WindState state;

    /** Called reflectively by MapStorage with the data name. */
    public WindSavedData(String name) {
        super(name);
    }

    /** Null until set or loaded. */
    WindState state() {
        return state;
    }

    void setState(WindState state) {
        this.state = state;
        markDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        state = WindState.readFrom(tag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        if (state != null) state.writeTo(tag);
    }
}
