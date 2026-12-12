package com.garden.weather.network;

import com.garden.weather.wind.WindStateReceiver;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

/**
 * Client side of {@link WindStateMessage}. Lives in common code so that a
 * dedicated server can register the channel without loading client classes;
 * the client proxy plugs in the real receiver.
 */
final class WindStateHandler implements IMessageHandler<WindStateMessage, IMessage> {

    private volatile WindStateReceiver receiver;

    void setReceiver(WindStateReceiver receiver) {
        this.receiver = receiver;
    }

    @Override
    public IMessage onMessage(WindStateMessage message, MessageContext ctx) {
        WindStateReceiver target = receiver;
        if (target != null) target.receive(message.dimension(), message.state());
        return null;
    }
}
