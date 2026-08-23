package com.garden.weather.client.camera;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

/** Позиция камеры, обновляется раз в клиентский тик. */
public final class ClientCamera {
    public static double x;
    public static double y;
    public static double z;

    public static void update(net.minecraft.entity.Entity view) {
        if (view == null) return;
        x = view.posX;
        y = view.posY;
        z = view.posZ;
    }

    private ClientCamera() {}
}
