package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Particle quad shapes written into a {@link VertexSink}. Coordinates are
 * relative to the camera. Face culling is off while weather is drawn, so
 * every shape is emitted once, not once per side.
 */
@SideOnly(Side.CLIENT)
public final class QuadWriter {

    private static final float EPSILON = 1.0e-4f;
    private static final float QUARTER_TURN = (float) (Math.PI / 2.0);
    /** A tumbleweed is two crossed vertical quads. */
    private static final int CROSS_PLANES = 2;
    /** Corner signs of a quad, in vertex order. */
    private static final float[] CORNER_P = { -1, -1, 1, 1 };
    private static final float[] CORNER_Q = { -1, 1, 1, -1 };

    private final VertexSink sink;
    private final RenderFrame frame;

    public QuadWriter(VertexSink sink, RenderFrame frame) {
        this.sink = sink;
        this.frame = frame;
    }

    public void color(float red, float green, float blue, float alpha) {
        sink.color(red, green, blue, alpha);
    }

    public void lightmap(int packed) {
        sink.lightmap(packed);
    }

    /** Quad stretched along a world direction and turned to face the camera (rain). */
    public void streak(double cx, double cy, double cz, float dirX, float dirY, float dirZ,
            float halfWidth, float halfLength, Sprite s) {
        float x = (float) cx, y = (float) cy, z = (float) cz;
        float len = length(dirX, dirY, dirZ);
        dirX /= len;
        dirY /= len;
        dirZ /= len;

        float viewLen = length(x, y, z);
        float viewX = x / viewLen, viewY = y / viewLen, viewZ = z / viewLen;
        float rightX = dirY * viewZ - dirZ * viewY;
        float rightY = dirZ * viewX - dirX * viewZ;
        float rightZ = dirX * viewY - dirY * viewX;
        float rightLen = length(rightX, rightY, rightZ);
        rightX = rightX / rightLen * halfWidth;
        rightY = rightY / rightLen * halfWidth;
        rightZ = rightZ / rightLen * halfWidth;
        dirX *= halfLength;
        dirY *= halfLength;
        dirZ *= halfLength;

        sink.vertex(x - rightX - dirX, y - rightY - dirY, z - rightZ - dirZ, s.maxU, s.minV);
        sink.vertex(x - rightX + dirX, y - rightY + dirY, z - rightZ + dirZ, s.maxU, s.maxV);
        sink.vertex(x + rightX + dirX, y + rightY + dirY, z + rightZ + dirZ, s.minU, s.maxV);
        sink.vertex(x + rightX - dirX, y + rightY - dirY, z + rightZ - dirZ, s.minU, s.minV);
    }

    /** Camera-facing quad rotated by {@code roll} in the screen plane. */
    public void billboard(double cx, double cy, double cz, float sizeX, float sizeY, float roll, Sprite s) {
        float cos = (float) Math.cos(roll);
        float sin = (float) Math.sin(roll);
        for (int i = 0; i < CORNER_P.length; i++) {
            float p = CORNER_P[i], q = CORNER_Q[i];
            float sx = (p * cos - q * sin) * sizeX;
            float sy = (p * sin + q * cos) * sizeY;
            sink.vertex(cx + frame.rotX * sx + frame.rotYZ * sy,
                    cy + frame.rotXZ * sy,
                    cz + frame.rotZ * sx + frame.rotXY * sy,
                    q > 0 ? s.maxU : s.minU, p > 0 ? s.minV : s.maxV);
        }
    }

    /** Horizontal quad rotated by {@code roll} around the vertical axis. */
    public void flat(double cx, double cy, double cz, float halfWidth, float halfDepth, float roll, Sprite s) {
        float cos = (float) Math.cos(roll);
        float sin = (float) Math.sin(roll);
        for (int i = 0; i < CORNER_P.length; i++) {
            float p = CORNER_P[i], q = CORNER_Q[i];
            sink.vertex(cx + (p * cos - q * sin) * halfWidth, cy, cz + (p * sin + q * cos) * halfDepth,
                    q > 0 ? s.maxU : s.minU, p > 0 ? s.minV : s.maxV);
        }
    }

    /** Two vertical quads crossed at a right angle, turned by {@code roll}. */
    public void cross(double cx, double cy, double cz, float halfWidth, float halfHeight, float roll, Sprite s) {
        for (int plane = 0; plane < CROSS_PLANES; plane++) {
            float phi = roll + QUARTER_TURN * plane;
            float dx = (float) Math.sin(phi);
            float dz = (float) Math.cos(phi);
            for (int i = 0; i < CORNER_P.length; i++) {
                float p = CORNER_P[i], q = CORNER_Q[i];
                sink.vertex(cx + dx * q * halfWidth, cy + p * halfHeight, cz + dz * q * halfWidth,
                        q > 0 ? s.maxU : s.minU, p > 0 ? s.minV : s.maxV);
            }
        }
    }

    /** Vertical quad on the block diagonal; texture rotated so its long side runs vertically. */
    public void diagonal(double cx, double cy, double cz, float halfWidth, float halfHeight, Sprite s) {
        sink.vertex(cx - halfWidth, cy - halfHeight, cz - halfWidth, s.minU, s.minV);
        sink.vertex(cx - halfWidth, cy + halfHeight, cz - halfWidth, s.maxU, s.minV);
        sink.vertex(cx + halfWidth, cy + halfHeight, cz + halfWidth, s.maxU, s.maxV);
        sink.vertex(cx + halfWidth, cy - halfHeight, cz + halfWidth, s.minU, s.maxV);
    }

    private static float length(float x, float y, float z) {
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        return len < EPSILON ? 1.0f : len;
    }
}
