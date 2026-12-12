package com.garden.weather.client.weather.system;

import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Camera position for distance checks of particles. */
@SideOnly(Side.CLIENT)
public final class CameraTracking implements WeatherSubsystem {

    private final ClientCamera camera;

    public CameraTracking(ClientCamera camera) {
        this.camera = camera;
    }

    @Override
    public String name() {
        return "camera";
    }

    @Override
    public void tick(TickContext ctx) {
        camera.update(ctx.view());
    }

    @Override
    public void reset() {
        // Camera position is overwritten on the next tick.
    }
}
