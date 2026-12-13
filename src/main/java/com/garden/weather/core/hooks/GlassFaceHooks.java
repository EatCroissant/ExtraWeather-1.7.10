package com.garden.weather.core.hooks;

import net.minecraft.block.Block;
import net.minecraft.block.BlockPane;
import net.minecraft.block.material.Material;

/** Copies cube glass into the two windings used by the terrain renderer. */
public final class GlassFaceHooks {
    private static final int QUAD_VERTICES = 4;
    /** Angelica packs the vertex colour as ABGR: alpha in the high byte. */
    private static final int ALPHA_SHIFT = 24;
    private static final ThreadLocal<GlassFaceHooks> SCRATCH = ThreadLocal.withInitial(GlassFaceHooks::new);

    public int[] vertices;
    public int[] states;
    public int[] shaderIds;
    public int count;
    private final GlassOutline far = new GlassOutline();
    private final GlassOutline near = new GlassOutline();

    private GlassFaceHooks() {
    }

    /**
     * Cube glass that the viewer sees through. Opaque cubes with glass material
     * (glowstone) keep the vanilla path: their neighbours cull the faces next
     * to them, so drawing them translucent would open holes into caves.
     */
    public static boolean supports(Block block) {
        return block.getMaterial() == Material.glass && block.getRenderType() == 0 && !block.isOpaqueCube();
    }

    public static boolean supportsPane(Block block) {
        return block instanceof BlockPane && block.getMaterial() == Material.glass;
    }

    public static void frostPane(Block block, int[] vertices, int first, int count,
            GlassOutline.Chunk chunk, int x, int y, int z) {
        if (chunk != null) chunk.applyPaneFrost(block, vertices, first, count, x, y, z);
    }

    /** The reversed winding faces the camera on the far side of the glass volume. */
    public static GlassFaceHooks far(Block block, int[] vertices, int start, int count,
            int[] states, int[] shaderIds) {
        if (!supports(block) || count == 0 || count % QUAD_VERTICES != 0) return null;
        GlassFaceHooks buffer = SCRATCH.get();
        GlassAppearance look = GlassAppearance.current();
        buffer.show(buffer.far, vertices, start, count, states, shaderIds, 0, look.innerAlpha, look, true);
        return buffer;
    }

    /** The outward winding faces the camera on the near side of the glass volume. */
    public void near(int[] vertices, int start, int count, int[] states, int[] shaderIds,
            Block block, GlassOutline.Chunk chunk, int x, int y, int z) {
        int edges = chunk == null ? 0 : chunk.exposedEdges(block, x, y, z);
        GlassAppearance look = GlassAppearance.current();
        show(near, vertices, start, count, states, shaderIds, edges, look.outerAlpha, look, false);
        if (chunk != null) chunk.applyFrost(near, block, x, y, z, false);
    }

    public void frostFar(Block block, GlassOutline.Chunk chunk, int x, int y, int z) {
        if (chunk != null) chunk.applyFrost(far, block, x, y, z, true);
    }

    private void show(GlassOutline outline, int[] source, int start, int count, int[] sourceStates,
            int[] sourceIds, int edges, int alpha, GlassAppearance look, boolean reversed) {
        outline.build(source, start, count, sourceStates, sourceIds, edges, alpha, look.rimAlpha(),
                look.ornament, reversed, ALPHA_SHIFT);
        this.vertices = outline.vertices;
        this.states = outline.states;
        this.shaderIds = outline.shaderIds;
        this.count = outline.count;
    }
}
