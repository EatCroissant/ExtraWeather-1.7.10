package com.garden.weather.client.weather.glass;

import com.garden.weather.client.world.climate.PrecipitationType;

import net.minecraft.block.Block;
import net.minecraft.block.BlockPane;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.ArrayList;
import java.util.List;

/**
 * One block that carries weather decals: a see-through glass block or pane,
 * or (when {@link #solid}) an opaque block whose rain-exposed sides get wet.
 */
final class GlassSurface {
    static final float HALF_PANE = 1f / 16f;
    private static final float CENTER = 0.5f;
    static final int RIM_LEFT = 1, RIM_RIGHT = 2, RIM_BOTTOM = 4, RIM_TOP = 8;
    /** Rim bits in the order of {@link Face#rimLevel}. */
    static final int[] RIM_EDGES = { RIM_LEFT, RIM_RIGHT, RIM_BOTTOM, RIM_TOP };
    static final ForgeDirection[] SIDES = {
            ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.EAST
    };

    final int x, y, z;
    final Block block;
    final int shape;
    /** An opaque block: only rain drops and drips, no frost, sand or breath. */
    final boolean solid;
    final List<Face> faces = new ArrayList<>(6);
    PrecipitationType climate = PrecipitationType.NONE;
    long climateEpoch;
    float sand;
    /** Snow lying on the open top, 0..1: builds over minutes of snowfall. */
    float roofSnow;
    /**
     * Shares of the neighbourhood that are cold and desert (1 deep in a zone,
     * less near a climate border): frost and snow scale with the first, sand
     * with the second.
     */
    float snowShare, sandShare;
    int light;
    /** Nothing that can hold water under the block: drops hang from its bottom edges. */
    boolean openBelow;
    /**
     * Discovered while weather was already going on (not just placed): on the
     * first climate update it takes the settled state instead of growing it.
     */
    boolean settleOnClimate;

    /** See-through glass: glowstone and other opaque glass-material cubes are walls, not windows. */
    static boolean supports(Block block) {
        return block.getMaterial() == Material.glass && !block.isOpaqueCube()
                && (block.getRenderType() == 0 || block instanceof BlockPane);
    }

    static int shape(World world, int x, int y, int z, Block block) {
        if (!(block instanceof BlockPane)) return 0;
        int connections = 0;
        BlockPane pane = (BlockPane) block;
        for (int i = 0; i < SIDES.length; i++) {
            ForgeDirection side = SIDES[i];
            if (pane.canPaneConnectTo(world, x + side.offsetX, y, z + side.offsetZ, side)) {
                connections |= 1 << i;
            }
        }
        return connections == 0 ? 15 : connections;
    }

    GlassSurface(int x, int y, int z, Block block, int shape, boolean solid) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.block = block;
        this.shape = shape;
        this.solid = solid;
        if (block instanceof BlockPane) {
            addPane(shape, 4, 8, ForgeDirection.NORTH, ForgeDirection.SOUTH);
            addPane(shape, 1, 2, ForgeDirection.WEST, ForgeDirection.EAST);
        } else {
            for (ForgeDirection side : SIDES) {
                float plane = side.offsetX > 0 || side.offsetZ > 0 ? 1f : 0f;
                faces.add(new Face(side, plane, 0f, 1f, 0f, 1f));
            }
            faces.add(new Face(ForgeDirection.UP, 1f, 0f, 1f, 0f, 1f));
            faces.add(new Face(ForgeDirection.DOWN, 0f, 0f, 1f, 0f, 1f));
        }
    }

    private void addPane(int shape, int low, int high, ForgeDirection side, ForgeDirection opposite) {
        if ((shape & (low | high)) == 0) return;
        float min = (shape & low) != 0 ? 0f : CENTER;
        float max = (shape & high) != 0 ? 1f : CENTER;
        faces.add(new Face(side, CENTER, min, max, 0f, 1f));
        faces.add(new Face(opposite, CENTER, min, max, 0f, 1f));
        boolean alongX = side.offsetZ != 0;
        faces.add(new Face(ForgeDirection.UP, 1f,
                alongX ? min : CENTER - HALF_PANE, alongX ? max : CENTER + HALF_PANE,
                alongX ? CENTER - HALF_PANE : min, alongX ? CENTER + HALF_PANE : max));
    }

    Face continuation(Face from, float u) {
        for (Face face : faces) {
            if (face.visible && face.side == from.side && face.plane == from.plane
                    && u >= face.minU && u <= face.maxU) return face;
        }
        return null;
    }

    /** The visible face of this block lying in the same plane and facing the same way as {@code from}. */
    Face matching(Face from) {
        for (Face face : faces) {
            if (face.visible && face.side == from.side && face.plane == from.plane) return face;
        }
        return null;
    }

    boolean touches(ForgeDirection side) {
        if (shape == 0 || side.offsetY != 0) return true;
        for (int i = 0; i < SIDES.length; i++) {
            if (SIDES[i] == side) return (shape & 1 << i) != 0;
        }
        return false;
    }

    static final class Face {
        static final int COPLANAR_CORNER = 0;
        static final int SIDE_CORNER = 1;
        static final int END_CORNER = 2;
        static final int DIAGONAL_FACES = 3;
        final ForgeDirection side;
        final float plane, minU, maxU, minV, maxV;
        boolean visible;
        boolean exposed;
        boolean inside;
        PrecipitationType exposureClimate = PrecipitationType.NONE;
        int frostRim;
        /** Frost spreads onto the block beside this window edge (RIM_* bits). */
        int coplanarSpill;
        /** Frost spreads onto the block across the corner in front of this edge (RIM_* bits). */
        int cornerSpill;
        /**
         * Four corner bits per receiving face: coplanar, wrapped along the side, and wrapped along the end.
         */
        int diagonalSpill;
        int frostLight;
        final int[] spillLight = new int[RIM_EDGES.length];
        int[] diagonalLight;
        float frost, previousFrost;
        /** 1 while the face is out in the weather, 0 on the room side; eased so a new roof fades the frost. */
        float outside, previousOutside;
        /** Per rim edge (order of {@link #RIM_EDGES}): eased towards the frostRim bit. */
        final float[] rimLevel = new float[RIM_EDGES.length];
        final float[] previousRimLevel = new float[RIM_EDGES.length];
        int beads;
        GlassWeather.EdgeDrop[] hangingDrops;

        Face(ForgeDirection side, float plane, float minU, float maxU, float minV, float maxV) {
            this.side = side;
            this.plane = plane;
            this.minU = minU;
            this.maxU = maxU;
            this.minV = minV;
            this.maxV = maxV;
        }

        boolean horizontal() {
            return side.offsetY != 0;
        }

        boolean alongX() {
            return side.offsetZ != 0;
        }

        /**
         * Unit step out of a face across rim edge {@code index} (order of
         * {@link #RIM_EDGES}): left/right run along u, bottom/top along v
         * (y on vertical faces, z on horizontal ones).
         */
        int edgeStepX(int index) {
            return index < 2 && (alongX() || horizontal()) ? (index == 0 ? -1 : 1) : 0;
        }

        int edgeStepY(int index) {
            return index < 2 || horizontal() ? 0 : index == 2 ? -1 : 1;
        }

        int edgeStepZ(int index) {
            if (horizontal()) return index < 2 ? 0 : index == 2 ? -1 : 1;
            return index < 2 && !alongX() ? (index == 0 ? -1 : 1) : 0;
        }

        /** Corner number for the side edge {@code side} (0 left, 1 right) and the end {@code end} (0 bottom, 1 top). */
        static int corner(int side, int end) {
            return side + end * 2;
        }

        static int diagonalIndex(int mode, int side, int end) {
            return mode * RIM_EDGES.length + corner(side, end);
        }

        void addDiagonal(int index, int light) {
            if (diagonalLight == null) diagonalLight = new int[DIAGONAL_FACES * RIM_EDGES.length];
            diagonalSpill |= 1 << index;
            diagonalLight[index] = light;
        }

        float width() {
            return maxU - minU;
        }

        float depth() {
            return maxV - minV;
        }

        boolean faces(GlassSurface glass, double x, double y, double z) {
            double offset = horizontal() ? y - glass.y : alongX() ? z - glass.z : x - glass.x;
            return (offset - plane) * (side.offsetX + side.offsetY + side.offsetZ) > 0;
        }

        double x(GlassSurface glass, float u, float lift) {
            return glass.x + (double) (horizontal() || alongX() ? u : plane) + lift * side.offsetX;
        }

        double y(GlassSurface glass, float v, float lift) {
            return glass.y + (double) (horizontal() ? plane : v) + lift * side.offsetY;
        }

        double z(GlassSurface glass, float u, float v, float lift) {
            return glass.z + (double) (horizontal() ? v : alongX() ? plane : u) + lift * side.offsetZ;
        }
    }
}
