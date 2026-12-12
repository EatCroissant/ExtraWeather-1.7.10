package com.garden.weather.server.wind;

import com.garden.weather.network.WeatherNetwork;
import com.garden.weather.wind.WindControl;
import com.garden.weather.wind.WindState;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The authoritative wind of every loaded server dimension.
 *
 * The state is tiny (seed + optional override) and changes only on request,
 * so it is sent on login, dimension change and respawn, and to the whole
 * dimension when it changes; the field itself is computed by both sides.
 *
 * Server thread only.
 */
public final class ServerWind implements WindControl {

    private static final String DATA_NAME = "particlerain_wind";
    /** Gives every dimension of one world its own natural wind. */
    private static final long DIMENSION_SALT = 0x57494E44L;

    private final WeatherNetwork network;
    /** By dimension id; dropped when the dimension unloads. */
    private final Map<Integer, WindSavedData> loaded = new ConcurrentHashMap<Integer, WindSavedData>();

    public ServerWind(WeatherNetwork network) {
        this.network = network;
    }

    /** World events live on the Forge bus, player events on the FML bus in 1.7.10. */
    public void register() {
        MinecraftForge.EVENT_BUS.register(new WorldListener());
        FMLCommonHandler.instance().bus().register(new PlayerListener());
    }

    @Override
    public WindState state(World world) {
        return data(world).state();
    }

    @Override
    public void setOverride(World world, float angleRadians, float speed) {
        update(world, state(world).withOverride(angleRadians, speed));
    }

    @Override
    public void clearOverride(World world) {
        update(world, state(world).withoutOverride());
    }

    private void update(World world, WindState state) {
        data(world).setState(state);
        network.sendWindToDimension(world.provider.dimensionId, state);
    }

    private WindSavedData data(World world) {
        int dimension = world.provider.dimensionId;
        WindSavedData data = loaded.get(dimension);
        if (data == null) {
            data = load(world);
            loaded.put(dimension, data);
        }
        return data;
    }

    private static WindSavedData load(World world) {
        MapStorage storage = world.perWorldStorage;
        WindSavedData data = (WindSavedData) storage.loadData(WindSavedData.class, DATA_NAME);
        if (data == null) {
            data = new WindSavedData(DATA_NAME);
            storage.setData(DATA_NAME, data);
        }
        if (data.state() == null) data.setState(WindState.natural(naturalSeed(world)));
        return data;
    }

    private static long naturalSeed(World world) {
        return world.getSeed() ^ (DIMENSION_SALT * world.provider.dimensionId);
    }

    private void sync(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) return;
        World world = player.worldObj;
        network.sendWind((EntityPlayerMP) player, world.provider.dimensionId, state(world));
    }

    public final class WorldListener {
        @SubscribeEvent
        public void onUnload(WorldEvent.Unload event) {
            if (!event.world.isRemote) loaded.remove(event.world.provider.dimensionId);
        }
    }

    public final class PlayerListener {
        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            sync(event.player);
        }

        @SubscribeEvent
        public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
            sync(event.player);
        }

        @SubscribeEvent
        public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
            sync(event.player);
        }
    }
}
