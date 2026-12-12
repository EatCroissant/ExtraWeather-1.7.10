package com.garden.weather.core.hooks;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

/**
 * Applies glass opacity after the terrain shader samples the block texture.
 * Glass layers carry their opacity in the vertex alpha ({@link GlassAppearance}),
 * so a new opacity only rebuilds the meshes; the shader stays the same.
 */
public final class AngelicaGlassShaders {
    // Bits 0-2 encode mipmapping and alpha cutoff. Both Angelica vertex layouts carry bit 3.
    private static final int GLASS_LAYER = 8;
    private static final String VERTEX_SHADER = "sodium:blocks/block_layer_opaque.vsh";
    private static final String FRAGMENT_SHADER = "blocks/block_layer_opaque.fsh";
    private static volatile MaterialPair materials;

    private AngelicaGlassShaders() {
    }

    public static String applyOpacity(String source, String path) {
        if (VERTEX_SHADER.equals(path)) {
            return source.replace("out float v_MaterialMipBias;",
                    "out float v_MaterialMipBias;\nout float v_ExtraWeatherOpacity;")
                    .replace("v_MaterialMipBias = _material_mip_bias(_material_params);",
                            "v_MaterialMipBias = _material_mip_bias(_material_params);\n"
                            + "    v_ExtraWeatherOpacity = (_material_params & " + GLASS_LAYER + "u) != 0u ? 0.0 : 1.0;");
        }
        if (("sodium:" + FRAGMENT_SHADER).equals(path) || ("angelica:" + FRAGMENT_SHADER).equals(path)) {
            return source.replace("in float v_MaterialMipBias;",
                    "in float v_MaterialMipBias;\nin float v_ExtraWeatherOpacity;")
                    .replace("m_color += v_RdhFactor * correctionWeight;",
                            "m_color += v_RdhFactor * correctionWeight;\n"
                            + "    if (v_ExtraWeatherOpacity < 1.0) {\n"
                            + "        diffuseColor.a *= m_color.a;\n"
                            + "        m_color.a = 1.0;\n"
                            + "    }");
        }
        return source;
    }

    /**
     * Keep the same terrain pass and sampler as translucent glass. Use a distinct material
     * so render-pass optimization cannot move a half-transparent sprite into a cutout pass.
     */
    public static Object glassMaterial(Object base, boolean nearFace) {
        MaterialPair cached = materials;
        if (cached == null || cached.base != base) cached = prepareMaterial(base);
        return nearFace ? cached.near : cached.far;
    }

    private static synchronized MaterialPair prepareMaterial(Object base) {
        if (materials != null && materials.base == base) return materials;
        Object near = base;
        Object far = base;
        try {
            Class<?> type = base.getClass();
            Field pass = type.getField("pass");
            Field cutoff = type.getField("alphaCutoff");
            Field mipped = type.getField("mipped");
            Field packed = type.getField("packed");
            Constructor<?> constructor = type.getConstructor(pass.getType(), cutoff.getType(), boolean.class);
            Object passValue = pass.get(base);
            Object cutoffValue = cutoff.get(base);
            boolean mippedValue = mipped.getBoolean(base);
            Object nearCopy = constructor.newInstance(passValue, cutoffValue, mippedValue);
            Object farCopy = constructor.newInstance(passValue, cutoffValue, mippedValue);
            packed.setAccessible(true);
            packed.setInt(nearCopy, packed.getInt(nearCopy) | GLASS_LAYER);
            packed.setInt(farCopy, packed.getInt(farCopy) | GLASS_LAYER);
            near = nearCopy;
            far = farCopy;
        } catch (ReflectiveOperationException | RuntimeException error) {
            System.err.println("[ExtraWeather] Angelica glass opacity material: " + error);
        }
        materials = new MaterialPair(base, near, far);
        return materials;
    }

    private static final class MaterialPair {
        final Object base;
        final Object near;
        final Object far;

        MaterialPair(Object base, Object near, Object far) {
            this.base = base;
            this.near = near;
            this.far = far;
        }
    }
}
