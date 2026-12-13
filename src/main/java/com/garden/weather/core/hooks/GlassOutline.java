package com.garden.weather.core.hooks;

import com.garden.weather.client.render.GlassFrostTextures;
import com.garden.weather.client.weather.glass.GlassMeshFrost;

import net.minecraft.block.Block;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;

import java.util.Arrays;

/**
 * Splits rendered glass quads along the one-pixel frame of each face: the exposed
 * window rim keeps the texture alpha, the rest gets the surface alpha, and with
 * the ornament off the part inside the frame is left out.
 */
public final class GlassOutline {
    public static final int STRIDE = 8;
    private static final int COLOR = 5;
    private static final int LIGHT = 7;
    private static final float PIXEL = 1f / 16f;
    private static final float INNER_FACE_INSET = 1f / 256f;
    private static final int FACE_VERTICES = 4;
    /** Every face side: x-, x+, y-, y+, z-, z+ (two bits per axis). */
    private static final int ALL_EDGES = 63;
    private static final float POSITION_EPSILON = 1e-4f;

    public int[] vertices = new int[24 * STRIDE];
    public int[] states = new int[24];
    public int[] shaderIds = new int[24];
    public int count;

    private final float[] uCuts = new float[4];
    private final float[] vCuts = new float[4];
    private final int[] origin = new int[3];

    public void applyFrost(Block block, int metadata, int faces, boolean reversed) {
        applyFrost(vertices, 0, count, block, metadata, faces, reversed);
    }

    public static void applyFrost(int[] vertices, int first, int count, Block block, int metadata, int faces,
            boolean reversed) {
        if (faces == 0 || count % FACE_VERTICES != 0) return;
        for (int quad = first; quad < first + count; quad += FACE_VERTICES) {
            int start = quad * STRIDE;
            int side = faceSide(vertices, start, reversed);
            int variant = faces >>> (side * 5) & 31;
            if (variant == 0) continue;
            IIcon base = GlassFrostTextures.baseIcon(block, side, metadata);
            IIcon frost = GlassFrostTextures.variant(base, variant);
            if (frost == null) continue;
            float width = base.getMaxU() - base.getMinU();
            float height = base.getMaxV() - base.getMinV();
            if (width <= 0f || height <= 0f) continue;
            boolean matches = true;
            for (int vertex = 0; vertex < FACE_VERTICES; vertex++) {
                int offset = start + vertex * STRIDE;
                float u = (value(vertices, offset + 3) - base.getMinU()) / width;
                float v = (value(vertices, offset + 4) - base.getMinV()) / height;
                if (u < -0.01f || u > 1.01f || v < -0.01f || v > 1.01f) matches = false;
            }
            if (!matches) continue;
            for (int vertex = 0; vertex < FACE_VERTICES; vertex++) {
                int offset = start + vertex * STRIDE;
                float u = (value(vertices, offset + 3) - base.getMinU()) / width;
                float v = (value(vertices, offset + 4) - base.getMinV()) / height;
                vertices[offset + 3] = Float.floatToRawIntBits(frost.getInterpolatedU(u * 16));
                vertices[offset + 4] = Float.floatToRawIntBits(frost.getInterpolatedV(v * 16));
            }
        }
    }

    private static int faceSide(int[] vertices, int start, boolean reversed) {
        int next = start + STRIDE, last = start + 3 * STRIDE;
        float ux = value(vertices, next) - value(vertices, start);
        float uy = value(vertices, next + 1) - value(vertices, start + 1);
        float uz = value(vertices, next + 2) - value(vertices, start + 2);
        float vx = value(vertices, last) - value(vertices, start);
        float vy = value(vertices, last + 1) - value(vertices, start + 1);
        float vz = value(vertices, last + 2) - value(vertices, start + 2);
        int sign = reversed ? -1 : 1;
        float x = sign * (uy * vz - uz * vy), y = sign * (uz * vx - ux * vz), z = sign * (ux * vy - uy * vx);
        if (Math.abs(y) >= Math.max(Math.abs(x), Math.abs(z))) return y > 0f ? 1 : 0;
        if (Math.abs(z) >= Math.abs(x)) return z > 0f ? 3 : 2;
        return x > 0f ? 5 : 4;
    }

    public static int exposedEdges(IBlockAccess world, Block block, int x, int y, int z) {
        int metadata = world.getBlockMetadata(x, y, z);
        int mask = 0;
        if (!matches(world, block, metadata, x - 1, y, z)) mask |= 1;
        if (!matches(world, block, metadata, x + 1, y, z)) mask |= 2;
        if (!matches(world, block, metadata, x, y - 1, z)) mask |= 4;
        if (!matches(world, block, metadata, x, y + 1, z)) mask |= 8;
        if (!matches(world, block, metadata, x, y, z - 1)) mask |= 16;
        if (!matches(world, block, metadata, x, y, z + 1)) mask |= 32;
        return mask;
    }

    private static boolean matches(IBlockAccess world, Block block, int metadata, int x, int y, int z) {
        return world.getBlock(x, y, z) == block && world.getBlockMetadata(x, y, z) == metadata;
    }

    /**
     * Copies glass quads into {@link #vertices}, cut along the one-pixel frame of each face.
     *
     * @param rimEdges   window edges (bits of {@link #exposedEdges}) whose frame gets {@code rimAlpha}
     * @param alpha      vertex alpha of the rest of the surface
     * @param ornament   false drops the part inside the frame (the texture pattern)
     * @param reversed   emit the opposite winding (the inner surface)
     */
    public void build(int[] source, int first, int length, int[] sourceStates, int[] sourceIds,
            int rimEdges, int alpha, int rimAlpha, boolean ornament, boolean reversed, int alphaShift) {
        count = 0;
        int cutEdges = ornament ? rimEdges : ALL_EDGES;
        for (int quad = first; quad < first + length; quad += FACE_VERTICES) {
            int offset = quad * STRIDE;
            int uAxis = axis(source, offset, offset + STRIDE);
            int vAxis = axis(source, offset, offset + 3 * STRIDE);
            if (cutEdges == 0 || uAxis < 0 || vAxis < 0 || uAxis == vAxis
                    || !rectangular(source, offset, uAxis, vAxis)) {
                reserveQuad();
                int start = count;
                System.arraycopy(source, offset, vertices, count * STRIDE, FACE_VERTICES * STRIDE);
                for (int corner = 0; corner < FACE_VERTICES; corner++) {
                    if (sourceStates != null) states[count] = sourceStates[quad + corner];
                    if (sourceIds != null) shaderIds[count] = sourceIds[quad + corner];
                    int color = count++ * STRIDE + COLOR;
                    vertices[color] = withAlpha(vertices[color], alpha, alphaShift);
                }
                if (reversed) finishInnerFace(source, offset, start);
                continue;
            }
            float uBase = value(source, offset + uAxis);
            float vBase = value(source, offset + vAxis);
            float du = value(source, offset + STRIDE + uAxis) - uBase;
            float dv = value(source, offset + 3 * STRIDE + vAxis) - vBase;
            // The block corner in the buffer's coordinates: the low end of the face along each axis.
            origin[uAxis] = MathHelper.floor_float(Math.min(uBase, uBase + du) + POSITION_EPSILON);
            origin[vAxis] = MathHelper.floor_float(Math.min(vBase, vBase + dv) + POSITION_EPSILON);
            int columns = cuts(uCuts, uAxis, uBase, du, cutEdges);
            int rows = cuts(vCuts, vAxis, vBase, dv, cutEdges);
            int start = count;
            for (int row = 0; row < rows - 1; row++) {
                float v0 = vCuts[row], v1 = vCuts[row + 1];
                float vMid = vBase + dv * (v0 + v1) * 0.5f;
                for (int column = 0; column < columns - 1; column++) {
                    float u0 = uCuts[column], u1 = uCuts[column + 1];
                    float uMid = uBase + du * (u0 + u1) * 0.5f;
                    boolean frame = isRim(uAxis, uMid, cutEdges) || isRim(vAxis, vMid, cutEdges);
                    if (!ornament && !frame) continue;
                    boolean rim = isRim(uAxis, uMid, rimEdges) || isRim(vAxis, vMid, rimEdges);
                    int quadAlpha = rim ? rimAlpha : alpha;
                    reserveQuad();
                    vertex(source, quad, sourceStates, sourceIds, u0, v0, quadAlpha, alphaShift);
                    vertex(source, quad, sourceStates, sourceIds, u1, v0, quadAlpha, alphaShift);
                    vertex(source, quad, sourceStates, sourceIds, u1, v1, quadAlpha, alphaShift);
                    vertex(source, quad, sourceStates, sourceIds, u0, v1, quadAlpha, alphaShift);
                }
            }
            if (reversed) finishInnerFace(source, offset, start);
        }
    }

    private void finishInnerFace(int[] source, int offset, int first) {
        // Move the inner surface off the shared block boundary. Using the source
        // plane keeps every piece of a subdivided face at the same depth.
        for (int axis = 0; axis < 3; axis++) {
            float plane = value(source, offset + axis);
            if (plane != value(source, offset + STRIDE + axis)
                    || plane != value(source, offset + 2 * STRIDE + axis)
                    || plane != value(source, offset + 3 * STRIDE + axis)) continue;

            // The cross product of the original winding's diagonals points out of the block.
            int u = (axis + 1) % 3;
            int v = (axis + 2) % 3;
            float diagonal02U = value(source, offset + 2 * STRIDE + u) - value(source, offset + u);
            float diagonal02V = value(source, offset + 2 * STRIDE + v) - value(source, offset + v);
            float diagonal13U = value(source, offset + 3 * STRIDE + u) - value(source, offset + STRIDE + u);
            float diagonal13V = value(source, offset + 3 * STRIDE + v) - value(source, offset + STRIDE + v);
            float normal = diagonal02U * diagonal13V - diagonal02V * diagonal13U;
            if (normal == 0f) continue;

            int inset = Float.floatToRawIntBits(plane - Math.copySign(INNER_FACE_INSET, normal));
            for (int vertex = first; vertex < count; vertex++) {
                vertices[vertex * STRIDE + axis] = inset;
            }
            break;
        }
        for (int quad = first; quad < count; quad += FACE_VERTICES) reverseLast(quad);
    }

    /** Swaps corners 1 and 3 of the quad at {@code start}: the same quad, opposite facing. */
    private void reverseLast(int start) {
        int first = (start + 1) * STRIDE;
        int last = (start + 3) * STRIDE;
        for (int i = 0; i < STRIDE; i++) {
            int value = vertices[first + i];
            vertices[first + i] = vertices[last + i];
            vertices[last + i] = value;
        }
        int state = states[start + 1];
        states[start + 1] = states[start + 3];
        states[start + 3] = state;
        int id = shaderIds[start + 1];
        shaderIds[start + 1] = shaderIds[start + 3];
        shaderIds[start + 3] = id;
    }

    private static int axis(int[] source, int a, int b) {
        int axis = -1;
        for (int i = 0; i < 3; i++) {
            if (value(source, a + i) == value(source, b + i)) continue;
            if (axis != -1) return -1;
            axis = i;
        }
        return axis;
    }

    private static boolean rectangular(int[] source, int offset, int uAxis, int vAxis) {
        return axis(source, offset + STRIDE, offset + 2 * STRIDE) == vAxis
                && axis(source, offset + 3 * STRIDE, offset + 2 * STRIDE) == uAxis;
    }

    private int cuts(float[] cuts, int axis, float base, float length, int mask) {
        int n = 1;
        cuts[0] = 0f;
        float min = (origin[axis] + PIXEL - base) / length;
        float max = (origin[axis] + 1f - PIXEL - base) / length;
        if (hasEdge(mask, axis, false) && min > 0f && min < 1f) cuts[n++] = min;
        if (hasEdge(mask, axis, true) && max > 0f && max < 1f) cuts[n++] = max;
        cuts[n++] = 1f;
        Arrays.sort(cuts, 1, n - 1);
        return n;
    }

    private boolean isRim(int axis, float point, int mask) {
        return hasEdge(mask, axis, false) && point < origin[axis] + PIXEL
                || hasEdge(mask, axis, true) && point > origin[axis] + 1f - PIXEL;
    }

    private static boolean hasEdge(int mask, int axis, boolean high) {
        return (mask & 1 << (axis * 2 + (high ? 1 : 0))) != 0;
    }

    private void reserveQuad() {
        if (count + FACE_VERTICES <= states.length) return;
        int capacity = Math.max(count + FACE_VERTICES, states.length * 2);
        vertices = Arrays.copyOf(vertices, capacity * STRIDE);
        states = Arrays.copyOf(states, capacity);
        shaderIds = Arrays.copyOf(shaderIds, capacity);
    }

    private void vertex(int[] source, int quad, int[] sourceStates, int[] sourceIds,
            float u, float v, int alpha, int alphaShift) {
        int corner = v < 0.5f ? (u < 0.5f ? 0 : 1) : (u < 0.5f ? 3 : 2);
        int target = count * STRIDE;
        int start = quad * STRIDE;
        for (int i = 0; i < COLOR; i++) {
            int a = start + i;
            vertices[target + i] = Float.floatToRawIntBits(blend(value(source, a),
                    value(source, a + STRIDE), value(source, a + 2 * STRIDE), value(source, a + 3 * STRIDE), u, v));
        }
        int color = interpolatePacked(source, start + COLOR, 8, u, v);
        vertices[target + COLOR] = withAlpha(color, alpha, alphaShift);
        vertices[target + 6] = source[(quad + corner) * STRIDE + 6];
        vertices[target + LIGHT] = interpolatePacked(source, start + LIGHT, 16, u, v);
        if (sourceStates != null) states[count] = sourceStates[quad + corner];
        if (sourceIds != null) shaderIds[count] = sourceIds[quad + corner];
        count++;
    }

    private static int withAlpha(int color, int alpha, int shift) {
        return (color & ~(0xFF << shift)) | alpha << shift;
    }

    private static int interpolatePacked(int[] source, int a, int bits, float u, float v) {
        int result = 0;
        int mask = (1 << bits) - 1;
        for (int shift = 0; shift < 32; shift += bits) {
            result |= Math.round(blend((source[a] >>> shift) & mask, (source[a + STRIDE] >>> shift) & mask,
                    (source[a + 2 * STRIDE] >>> shift) & mask, (source[a + 3 * STRIDE] >>> shift) & mask, u, v)) << shift;
        }
        return result;
    }

    private static float value(int[] source, int index) {
        return Float.intBitsToFloat(source[index]);
    }

    private static float blend(float a, float b, float c, float d, float u, float v) {
        return (a + (b - a) * u) * (1f - v) + (d + (c - d) * u) * v;
    }

    /** The same chunk snapshot and origin that Celeritas uses to shade its block mesh. */
    public static final class Chunk {
        private final IBlockAccess world;
        private final int x, y, z;

        public Chunk(IBlockAccess world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        int exposedEdges(Block block, int localX, int localY, int localZ) {
            return world == null ? 0 : GlassOutline.exposedEdges(world, block, x + localX, y + localY, z + localZ);
        }

        void applyFrost(GlassOutline outline, Block block, int localX, int localY, int localZ, boolean reversed) {
            if (world == null) return;
            int blockX = x + localX, blockY = y + localY, blockZ = z + localZ;
            int faces = GlassMeshFrost.facesAt(blockX, blockY, blockZ);
            if (faces != 0) outline.applyFrost(block, world.getBlockMetadata(blockX, blockY, blockZ), faces, reversed);
        }

        void applyPaneFrost(Block block, int[] vertices, int first, int count, int localX, int localY, int localZ) {
            if (world == null) return;
            int blockX = x + localX, blockY = y + localY, blockZ = z + localZ;
            int faces = GlassMeshFrost.facesAt(blockX, blockY, blockZ);
            if (faces != 0) GlassOutline.applyFrost(vertices, first, count, block,
                    world.getBlockMetadata(blockX, blockY, blockZ), faces, false);
        }
    }
}
