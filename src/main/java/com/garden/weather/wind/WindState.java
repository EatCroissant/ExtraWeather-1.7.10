package com.garden.weather.wind;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Everything that defines the wind of one dimension. The wind itself is a
 * pure function of this state, the world time and the position
 * ({@link WindModel}), so the server sends only this, not the field.
 *
 * Immutable: safe to hand between the server, network and render threads.
 */
public final class WindState {

    private static final String TAG_SEED = "seed";
    private static final String TAG_OVERRIDDEN = "overridden";
    private static final String TAG_ANGLE = "angle";
    private static final String TAG_SPEED = "speed";

    private final long seed;
    private final boolean overridden;
    private final float angle;
    private final float speed;

    private WindState(long seed, boolean overridden, float angle, float speed) {
        this.seed = seed;
        this.overridden = overridden;
        this.angle = angle;
        this.speed = speed;
    }

    /** The drifting natural wind of {@code seed}. */
    public static WindState natural(long seed) {
        return new WindState(seed, false, 0.0f, 0.0f);
    }

    /** One fixed direction and speed everywhere; the seed is kept for later. */
    public WindState withOverride(float angleRadians, float speed) {
        return new WindState(seed, true, angleRadians, speed);
    }

    public WindState withoutOverride() {
        return natural(seed);
    }

    public long seed() {
        return seed;
    }

    public boolean isOverridden() {
        return overridden;
    }

    /** Override direction in radians, 0 = +X, PI/2 = +Z. Meaningless when not overridden. */
    public float angle() {
        return angle;
    }

    /** Override speed factor. Meaningless when not overridden. */
    public float speed() {
        return speed;
    }

    public void write(ByteBuf buf) {
        buf.writeLong(seed);
        buf.writeBoolean(overridden);
        buf.writeFloat(angle);
        buf.writeFloat(speed);
    }

    public static WindState read(ByteBuf buf) {
        return new WindState(buf.readLong(), buf.readBoolean(), buf.readFloat(), buf.readFloat());
    }

    public void writeTo(NBTTagCompound tag) {
        tag.setLong(TAG_SEED, seed);
        tag.setBoolean(TAG_OVERRIDDEN, overridden);
        tag.setFloat(TAG_ANGLE, angle);
        tag.setFloat(TAG_SPEED, speed);
    }

    /** @return null when the tag holds no wind (new or foreign data). */
    public static WindState readFrom(NBTTagCompound tag) {
        if (!tag.hasKey(TAG_SEED)) return null;
        return new WindState(tag.getLong(TAG_SEED), tag.getBoolean(TAG_OVERRIDDEN),
                tag.getFloat(TAG_ANGLE), tag.getFloat(TAG_SPEED));
    }

    @Override
    public String toString() {
        return overridden
                ? "override angleDeg=" + Math.toDegrees(angle) + " speed=" + speed
                : "natural seed=" + seed;
    }
}
