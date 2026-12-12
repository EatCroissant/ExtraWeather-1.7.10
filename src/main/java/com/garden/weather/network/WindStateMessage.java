package com.garden.weather.network;

import com.garden.weather.wind.WindState;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Server to client: the wind state of one dimension. */
public final class WindStateMessage implements IMessage {

    private int dimension;
    private WindState state;

    /** For the network codec. */
    public WindStateMessage() {
    }

    WindStateMessage(int dimension, WindState state) {
        this.dimension = dimension;
        this.state = state;
    }

    int dimension() {
        return dimension;
    }

    WindState state() {
        return state;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        dimension = buf.readInt();
        state = WindState.read(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimension);
        state.write(buf);
    }
}
