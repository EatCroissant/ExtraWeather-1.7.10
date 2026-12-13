package com.garden.weather.client.render;

import com.garden.weather.core.hooks.GlassAppearance;
import com.garden.weather.core.hooks.GlassFaceHooks;
import com.garden.weather.core.hooks.GlassOutline;
import com.garden.weather.client.weather.glass.GlassMeshFrost;

import cpw.mods.fml.relauncher.ReflectionHelper;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;

import java.lang.reflect.Field;
import java.nio.ByteOrder;

/** Adjusts only the glass vertices that the Forge chunk renderer just emitted. */
public final class ForgeGlassHooks {
    private static final int TRANSLUCENT_PASS = 1;
    private static final int VERTEX_STRIDE = 8;
    private static final int QUAD_STRIDE = 4 * VERTEX_STRIDE;
    private static final int ALPHA_SHIFT = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN ? 24 : 0;
    private static final Field BUFFER =
            ReflectionHelper.findField(Tessellator.class, "rawBuffer", "field_78405_h");
    private static final Field BUFFER_END =
            ReflectionHelper.findField(Tessellator.class, "rawBufferIndex", "field_147569_p");
    private static final Field VERTEX_COUNT =
            ReflectionHelper.findField(Tessellator.class, "vertexCount", "field_78406_i");
    private static final Field ADDED_VERTICES =
            ReflectionHelper.findField(Tessellator.class, "addedVertices", "field_78411_s");
    private static final ThreadLocal<GlassOutline> NEAR = ThreadLocal.withInitial(GlassOutline::new);
    private static final ThreadLocal<GlassOutline> FAR = ThreadLocal.withInitial(GlassOutline::new);

    private ForgeGlassHooks() {
    }

    public static int renderPass(Block block) {
        return GlassFaceHooks.supports(block) ? TRANSLUCENT_PASS : block.getRenderBlockPass();
    }

    public static boolean canRender(Block block, int pass) {
        // Glass must stay out of the depth buffer used to cull opaque terrain.
        return GlassFaceHooks.supports(block) ? pass == TRANSLUCENT_PASS : block.canRenderInPass(pass);
    }

    public static boolean render(RenderBlocks renderer, Block block, int x, int y, int z) {
        boolean cube = GlassFaceHooks.supports(block);
        if (!cube && !GlassFaceHooks.supportsPane(block)) return renderer.renderBlockByRenderType(block, x, y, z);
        Tessellator tessellator = Tessellator.instance;
        int start = end(tessellator);
        boolean rendered = renderer.renderBlockByRenderType(block, x, y, z);
        if (!rendered) return false;
        int end = end(tessellator);
        // A custom block renderer can flush or change draw mode. Only rewrite its
        // vertices when it left a complete range of quads in the chunk buffer.
        int[] vertices = buffer(tessellator);
        int length = end - start;
        if (length <= 0 || length % QUAD_STRIDE != 0 || vertices == null || end > vertices.length) return true;
        int frost = GlassMeshFrost.facesAt(x, y, z);
        if (!cube) {
            if (frost != 0) GlassOutline.applyFrost(vertices, start / VERTEX_STRIDE, length / VERTEX_STRIDE,
                    block, renderer.blockAccess.getBlockMetadata(x, y, z), frost, false);
            return true;
        }
        int edges = GlassOutline.exposedEdges(renderer.blockAccess, block, x, y, z);
        GlassAppearance look = GlassAppearance.current();
        GlassOutline near = NEAR.get();
        GlassOutline far = FAR.get();
        int vertexCount = length / VERTEX_STRIDE;
        near.build(vertices, start / VERTEX_STRIDE, vertexCount, null, null, edges,
                look.outerAlpha, look.rimAlpha(), look.ornament, false, ALPHA_SHIFT);
        far.build(vertices, start / VERTEX_STRIDE, vertexCount, null, null, 0,
                look.innerAlpha, look.rimAlpha(), look.ornament, true, ALPHA_SHIFT);
        if (frost != 0) {
            int meta = renderer.blockAccess.getBlockMetadata(x, y, z);
            near.applyFrost(block, meta, frost, false);
            far.applyFrost(block, meta, frost, true);
        }
        int nearLength = near.count * VERTEX_STRIDE;
        int farLength = far.count * VERTEX_STRIDE;
        int total = start + nearLength + farLength;
        // Grow the chunk buffer through the Tessellator, then overwrite the block's range.
        for (int offset = end; offset < total; offset += VERTEX_STRIDE) {
            tessellator.addVertex(0, 0, 0);
        }
        vertices = buffer(tessellator);
        System.arraycopy(near.vertices, 0, vertices, start, nearLength);
        System.arraycopy(far.vertices, 0, vertices, start + nearLength, farLength);
        rewind(tessellator, total);
        return true;
    }

    public static boolean renderFromInside(RenderBlocks renderer, Block block, int x, int y, int z) {
        return !GlassFaceHooks.supports(block) && renderer.renderBlockByRenderType(block, x, y, z);
    }

    /** Drops the vertices past {@code end} when the copy is shorter than the source. */
    private static void rewind(Tessellator tessellator, int end) {
        int current = end(tessellator);
        if (current <= end) return;
        try {
            BUFFER_END.setInt(tessellator, end);
            VERTEX_COUNT.setInt(tessellator, VERTEX_COUNT.getInt(tessellator) - (current - end) / VERTEX_STRIDE);
            ADDED_VERTICES.setInt(tessellator, ADDED_VERTICES.getInt(tessellator) - (current - end) / VERTEX_STRIDE);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Cannot shorten the chunk vertex buffer", error);
        }
    }

    private static int end(Tessellator tessellator) {
        try {
            return BUFFER_END.getInt(tessellator);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Cannot read the chunk vertex count", error);
        }
    }

    private static int[] buffer(Tessellator tessellator) {
        try {
            return (int[]) BUFFER.get(tessellator);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Cannot read the chunk vertex buffer", error);
        }
    }
}
