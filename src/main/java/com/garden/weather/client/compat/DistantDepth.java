package com.garden.weather.client.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Optional DH API. The renderer owns the texture and can replace it on resize. */
public final class DistantDepth {
    private Field proxy, payload;
    private Method depth;
    private boolean unavailable;

    public int texture() {
        if (unavailable) return 0;
        try {
            if (proxy == null) {
                String api = "com.seibel.distanthorizons.api.";
                proxy = Class.forName(api + "DhApi$Delayed").getField("renderProxy");
                depth = proxy.getType().getMethod("getDhDepthTextureId");
                payload = depth.getReturnType().getField("payload");
            }
            Object renderer = proxy.get(null);
            if (renderer == null) return 0;
            Object id = payload.get(depth.invoke(renderer));
            return id instanceof Integer ? Math.max(0, (Integer) id) : 0;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            unavailable = true;
            return 0;
        }
    }
}
