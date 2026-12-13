package com.garden.weather.client.weather.glass;

import com.garden.weather.client.render.stage.BeforeTranslucentRenderer;
import com.garden.weather.client.render.stage.WorldRenderStages;
import com.garden.weather.client.render.GlassFrostTextures;
import com.garden.weather.client.weather.glass.GlassSurface.Face;
import com.garden.weather.client.weather.glass.GlassWeather.Breath;
import com.garden.weather.client.weather.glass.GlassWeather.Drop;
import com.garden.weather.client.weather.glass.GlassWeather.EdgeDrop;
import com.garden.weather.client.weather.glass.GlassWeather.Flake;
import com.garden.weather.client.weather.glass.GlassWeather.Impact;
import com.garden.weather.client.world.ChunkGeometry;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.core.hooks.GlassAppearance;
import com.garden.weather.core.hooks.GlassFaceHooks;
import com.garden.weather.core.hooks.GlassOutline;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.Sprite;
import com.garden.weather.particle.render.SpriteSet;
import com.garden.weather.particle.render.TextureLayer;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.block.BlockStainedGlassPane;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Draws weather decals in world space. Frost uses the glass depth mask when
 * drawing either side of the window.
 */
public final class GlassWeatherRenderer implements BeforeTranslucentRenderer {
    private static final ResourceLocation ATLAS =
            new ResourceLocation("particlerain", "textures/glass/weather.png");
    private static final ResourceLocation FROST_ATLAS =
            new ResourceLocation("particlerain", "textures/glass/frost.png");
    private static final ResourceLocation RAIN_ATLAS =
            new ResourceLocation("particlerain", "textures/glass/rain.png");
    private static final int ATLAS_COLUMNS = 4;
    private static final float RAIN_PIXEL = 1f / 16f;
    private static final float RAIN_TILE_RADIUS = 4f * RAIN_PIXEL;
    private static final float PATTERN_LIFT = 0.002f;
    private static final float RIM_LIFT = 0.003f;
    private static final float DROP_LIFT = 0.004f;
    private static final float TOP_LIFT = 0.005f;
    private static final float TOP_FROST_LIFT = 1f / 1024f;
    private static final float DEPTH_OFFSET_FACTOR = -1f;
    private static final float DEPTH_OFFSET_UNITS = -4f;
    /** A constant depth bias keeps a coplanar rim stable even at a grazing angle. */
    private static final float FROST_DEPTH_OFFSET_UNITS = -1f;
    private static final float MIN_ALPHA = 1f / 255f;
    /** Glass texels at least this opaque hide what lies behind them (frame, ornament). */
    private static final float SOLID_GLASS_ALPHA = 0.6f;
    /** Atlas tile of the snow banked on top of the glass. */
    private static final int SNOW_DRIFT = 7;
    private static final int SMALL_STREAM = 3;
    private static final int LARGE_STREAM = 4;
    private static final int RING = 5;
    private static final int SMALL_RIM_DROP = 6;
    private static final int LARGE_RIM_DROP = 7;
    private static final int FALLING_DROP = 8;
    private static final int BREATH = 12;
    private static final int FROST_RIM = 13;
    private static final int SAND_RIM = 14;
    private static final int SAND_FILM = 15;
    /** Snow on a glass roof: a thin bank along the outer edges, from the first to the full level, blocks. */
    private static final float DRIFT_MIN_DEPTH = 0.05f;
    private static final float DRIFT_MAX_DEPTH = 2f / 16f;
    private static final float DRIFT_OPACITY = 0.55f;
    /** Sand on a glass roof: a band along the outer edges, this share of the side rim depth. */
    private static final float ROOF_RIM_DEPTH = 0.8f;
    /** The drift reaches full opacity at this roof snow level, then only grows deeper. */
    private static final float DRIFT_FADE_IN = 0.25f;
    /** Water on stone: darker and fainter than on glass, never a bright stream. */
    private static final float WET_SHADE = 0.55f;
    private static final float WET_OPACITY = 0.7f;
    private static final float ROOF_FROST_OPACITY = 0.65f;
    private static final float FROST_SPILL_DEPTH = 2f / 16f;
    private static final float FROST_SPILL_OPACITY = 0.25f;
    /** Decals behind the glass when they cannot be drawn under it (no translucent stage). */
    private static final float SEEN_THROUGH_OPACITY = 0.45f;
    private static final float FULL = 1f;
    /** The rim on the room side of a window: condensation, not the outer frost. */
    private static final float INSIDE_RIM_OPACITY = 0.90f;
    /** Rim depth from the frame into the pane, blocks, at the first and the full level. */
    private static final float RIM_MIN_DEPTH = 0.06f;
    private static final float RIM_MAX_DEPTH = 0.42f;
    /** The rim reaches full opacity at this level, then only grows deeper. */
    private static final float RIM_FADE_IN = 0.35f;
    /** Sand piles up on the sill and barely sticks under the lintel. */
    private static final float SAND_SILL_DEPTH = 1.5f;
    private static final float SAND_LINTEL_DEPTH = 0.45f;
    private static final float SAND_FILM_OPACITY = 0.55f;
    /** Dust on the room side of a desert window: paler and shallower than outside. */
    private static final float INSIDE_SAND_OPACITY = 0.4f;
    private static final float INSIDE_SAND_GROWTH = 0.5f;
    private static final float SAND_TOP_OPACITY = 0.93f;
    /** Breath fogs the glass harder when the pane is cold. */
    private static final float BREATH_OPACITY = 0.5f;
    private static final float COLD_BREATH_OPACITY = 0.78f;
    private static final float BREATH_GROWTH_TICKS = 10f;
    private static final float BREATH_FADE_START = 14f;
    private static final float BREATH_MIN_RADIUS = 0.16f;
    private static final float BREATH_RADIUS_GROWTH = 0.26f;
    private static final float BREATH_ASPECT = 0.65f;
    private static final float BREATH_RISE = 0.045f;
    /** A breath from farther away spreads this much wider at the weakest. */
    private static final float BREATH_FAR_SPREAD = 0.6f;
    /** Frost and snow creeping off the glass onto the block beside it: at most three texels, thinning out. */
    private static final float SPILL_MAX_DEPTH = 3f / 16f;
    /** Pixels per block edge: rim and spill tiles map one texel to one block pixel. */
    private static final float TEXELS = 16f;
    private static final int QUAD_CORNERS = 4;
    /** Two triangles along the near-to-far diagonal, expressed as degenerate quads. */
    private static final int[] CORNER_TRIANGLES = {0, 1, 2, 2, 0, 2, 3, 3};
    private static final float SPILL_OPACITY = 0.85f;

    private final GlassWeather weather;
    private final SpriteSet snow;
    private final WeatherSettings settings;
    private final WorldRenderStages stages;
    private final GlassOutline depthOutline = new GlassOutline();
    private final int[] depthFace = new int[QUAD_CORNERS * GlassOutline.STRIDE];
    private final FloatBuffer modelView = BufferUtils.createFloatBuffer(16);
    private final List<GlassSurface> visibleSurfaces = new ArrayList<>();

    public GlassWeatherRenderer(GlassWeather weather, SpriteSet snow, WeatherSettings settings,
            WorldRenderStages stages) {
        this.weather = weather;
        this.snow = snow;
        this.settings = settings;
        this.stages = stages;
        // Share one preloaded atlas across all glass textures and let Minecraft reload it with resource packs.
        TextureManager textures = Minecraft.getMinecraft().getTextureManager();
        if (textures.getTexture(FROST_ATLAS) == null) {
            textures.loadTexture(FROST_ATLAS, new SimpleTexture(FROST_ATLAS));
        }
    }

    @Override
    public void renderBeforeTranslucent(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        weather.collectRenderableSurfaces(mc.theWorld, visibleSurfaces);
        render(mc, partialTicks, false, true, true, FULL);
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        weather.collectRenderableSurfaces(mc.theWorld, visibleSurfaces);
        if (visibleSurfaces.isEmpty() || mc.renderViewEntity == null) return;
        primeGlassDepth(mc, event.partialTicks);
        if (stages.beforeTranslucentRan()) {
            render(mc, event.partialTicks, true, false, false, FULL);
        } else {
            render(mc, event.partialTicks, true, true, true, SEEN_THROUGH_OPACITY);
        }
    }

    /**
     * Translucent terrain does not write depth, so whatever is drawn after it
     * would show through the frame of nearer glass. Cube faces and the vanilla
     * pane mesh are written into the depth buffer first, only where their
     * texture is solid (the frame and the ornament), so decals, flakes and
     * drops behind them are hidden there and still seen through the clear part.
     */
    private void primeGlassDepth(Minecraft mc, float partialTicks) {
        RenderFrame frame = new RenderFrame(mc.renderViewEntity, partialTicks);
        Tessellator tessellator = Tessellator.instance;
        RenderBlocks paneRenderer = new RenderBlocks(mc.theWorld);
        GlassAppearance appearance = GlassAppearance.current();
        mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColorMask(false, false, false, false);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, SOLID_GLASS_ALPHA);
        try {
            tessellator.startDrawingQuads();
            tessellator.setTranslation(-frame.cameraX(), -frame.cameraY(), -frame.cameraZ());
            for (GlassSurface glass : visibleSurfaces) {
                if (glass.solid) continue;
                if (glass.shape != 0) {
                    paneRenderer.renderBlockByRenderType(glass.block, glass.x, glass.y, glass.z);
                    continue;
                }
                int meta = mc.theWorld.getBlockMetadata(glass.x, glass.y, glass.z);
                int rimEdges = appearance.outerAlpha == appearance.rimAlpha() && appearance.ornament ? 0
                        : GlassOutline.exposedEdges(mc.theWorld, glass.block, glass.x, glass.y, glass.z);
                for (Face face : glass.faces) {
                    if (!face.visible) continue;
                    IIcon icon = glass.block.getIcon(face.side.ordinal(), meta);
                    if (icon == null) continue;
                    boolean near = face.faces(glass, frame.cameraX(), frame.cameraY(), frame.cameraZ());
                    writeCubeDepth(tessellator, glass, face, icon, appearance, rimEdges, near);
                }
            }
            tessellator.draw();
        } finally {
            tessellator.setTranslation(0, 0, 0);
            GL11.glPopAttrib();
        }
    }

    private void writeCubeDepth(Tessellator tessellator, GlassSurface glass, Face face, IIcon icon,
            GlassAppearance appearance, int rimEdges, boolean near) {
        // Build in block-local coordinates so the far face retains the terrain mesh's inset.
        boolean forwardWinding = face.side == ForgeDirection.SOUTH || face.side == ForgeDirection.WEST
                || face.side == ForgeDirection.DOWN;
        for (int k = 0; k < QUAD_CORNERS; k++) {
            int corner = forwardWinding ? k : (QUAD_CORNERS - k) % QUAD_CORNERS;
            float u = corner == 1 || corner == 2 ? face.maxU : face.minU;
            float v = corner >= 2 ? face.maxV : face.minV;
            int start = k * GlassOutline.STRIDE;
            depthFace[start] = Float.floatToRawIntBits((float) (face.x(glass, u, 0f) - glass.x));
            depthFace[start + 1] = Float.floatToRawIntBits((float) (face.y(glass, v, 0f) - glass.y));
            depthFace[start + 2] = Float.floatToRawIntBits((float) (face.z(glass, u, v, 0f) - glass.z));
            depthFace[start + 3] = Float.floatToRawIntBits(icon.getInterpolatedU(textureU(face, u) * TEXELS));
            depthFace[start + 4] = Float.floatToRawIntBits(icon.getInterpolatedV(textureV(face, v) * TEXELS));
            depthFace[start + 5] = -1;
        }
        depthOutline.build(depthFace, 0, QUAD_CORNERS, null, null, near ? rimEdges : 0,
                near ? appearance.outerAlpha : appearance.innerAlpha, appearance.rimAlpha(),
                appearance.ornament, !near, 24);
        for (int i = 0; i < depthOutline.count; i++) {
            int start = i * GlassOutline.STRIDE;
            int[] vertices = depthOutline.vertices;
            float alpha = (vertices[start + 5] >>> 24) / 255f;
            tessellator.setColorRGBA_F(1f, 1f, 1f, alpha);
            tessellator.addVertexWithUV(glass.x + (double) Float.intBitsToFloat(vertices[start]),
                    glass.y + (double) Float.intBitsToFloat(vertices[start + 1]),
                    glass.z + (double) Float.intBitsToFloat(vertices[start + 2]),
                    Float.intBitsToFloat(vertices[start + 3]), Float.intBitsToFloat(vertices[start + 4]));
        }
    }

    /** Block texture u at face position {@code u}, as {@code RenderBlocks} maps each side. */
    private static float textureU(Face face, float u) {
        switch (face.side) {
            case NORTH:
            case EAST:
                return 1f - u;
            default:
                return u;
        }
    }

    /** Block texture v at face position {@code v}: sides run top-down, the top and bottom along z. */
    private static float textureV(Face face, float v) {
        return face.horizontal() ? v : 1f - v;
    }

    /**
     * Which sides of the panes to draw, and how much of the far side shows.
     * Wet opaque blocks are drawn in one pass only, under translucent terrain when it can be.
     */
    private static final class Pass {
        final boolean front, back, solids;
        final float backOpacity;
        final RenderFrame frame;

        Pass(RenderFrame frame, boolean front, boolean back, boolean solids, float backOpacity) {
            this.frame = frame;
            this.front = front;
            this.back = back;
            this.solids = solids;
            this.backOpacity = backOpacity;
        }

        /** Opacity of a decal on this face in this pass, 0 when the pass skips it. */
        float opacity(GlassSurface glass, Face face) {
            boolean facing = face.faces(glass, frame.cameraX(), frame.cameraY(), frame.cameraZ());
            if (glass.solid) return solids && facing ? FULL : 0f;
            if (facing) return front ? FULL : 0f;
            return back ? backOpacity : 0f;
        }
    }

    private void render(Minecraft mc, float partialTicks, boolean front, boolean back, boolean solids, float backOpacity) {
        if (visibleSurfaces.isEmpty() || mc.renderViewEntity == null) return;

        RenderFrame frame = new RenderFrame(mc.renderViewEntity, partialTicks);
        Pass pass = new Pass(frame, front, back, solids, backOpacity);
        Tessellator tessellator = Tessellator.instance;
        GL11.glPushAttrib(GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_ENABLE_BIT);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, MIN_ALPHA);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
        mc.entityRenderer.enableLightmap(partialTicks);
        try {
            if (front) drawColdDecals(mc, tessellator, frame, visibleSurfaces);

            GL11.glPolygonOffset(DEPTH_OFFSET_FACTOR, DEPTH_OFFSET_UNITS);
            mc.getTextureManager().bindTexture(ATLAS);
            tessellator.startDrawingQuads();
            for (GlassSurface glass : visibleSurfaces) {
                drawPatterns(tessellator, frame, glass, pass);
            }
            if (pass.front) {
                for (Breath breath : weather.breaths) drawBreath(tessellator, frame, breath);
            }
            tessellator.draw();

            if (!weather.flakes.isEmpty()) {
                mc.getTextureManager().bindTexture(TextureLayer.WEATHER_ATLAS.texture());
                tessellator.startDrawingQuads();
                float opacity = settings.snow().opacity() / 100f;
                for (Flake flake : weather.flakes) {
                    drawFlake(tessellator, frame, flake, snow.get(flake.sprite),
                            opacity * pass.opacity(flake.glass, flake.face));
                }
                tessellator.draw();
            }

            mc.getTextureManager().bindTexture(RAIN_ATLAS);
            tessellator.startDrawingQuads();
            float opacity = settings.rain().opacity() / 100f;
            for (Drop drop : weather.drops) {
                drawDrop(tessellator, frame, drop, opacity * pass.opacity(drop.glass, drop.face));
            }
            for (EdgeDrop drop : weather.edgeDrops) {
                drawEdgeDrop(tessellator, frame, drop, opacity * pass.opacity(drop.glass, drop.face));
            }
            for (Impact impact : weather.impacts) {
                drawImpact(tessellator, frame, impact, opacity * pass.opacity(impact.glass, impact.face));
            }
            tessellator.draw();
        } finally {
            mc.entityRenderer.disableLightmap(partialTicks);
            GL11.glPolygonOffset(0f, 0f);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1f);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glPopAttrib();
            GL11.glColor4f(1f, 1f, 1f, 1f);
        }
    }

    private void drawColdDecals(Minecraft mc, Tessellator tessellator, RenderFrame frame,
            Collection<GlassSurface> surfaces) {
        modelView.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, modelView);
        float viewX = modelView.get(2), viewY = modelView.get(6), viewZ = modelView.get(10);
        List<ColdFace> ordered = new ArrayList<>();
        for (GlassSurface glass : surfaces) {
            if (glass.solid) continue;
            double distance = Math.max(Math.abs(glass.x + 0.5 - frame.cameraX()),
                    Math.abs(glass.z + 0.5 - frame.cameraZ()));
            float rangeOpacity = (float) Math.min(1, GlassChunkIndex.RADIUS - distance / ChunkGeometry.SIZE);
            if (rangeOpacity <= MIN_ALPHA) continue;
            for (Face face : glass.faces) {
                if (!face.visible) continue;
                boolean near = face.faces(glass, frame.cameraX(), frame.cameraY(), frame.cameraZ());
                if (!near && glass.shape != 0 && !face.horizontal()
                        && !(glass.block instanceof BlockStainedGlassPane)) continue;
                float seen = rangeOpacity * (near ? FULL : SEEN_THROUGH_OPACITY);
                float frost = frostAlpha(face, frame.partialTicks()) * seen;
                float snow = face.side == ForgeDirection.UP && face.exposed && !weather.rainingOn(face)
                        ? glass.roofSnow : 0f;
                if (snow <= MIN_ALPHA && (frost <= MIN_ALPHA
                        || (face.frostRim | face.coplanarSpill | face.cornerSpill | face.diagonalSpill) == 0)) continue;
                float u = (face.minU + face.maxU) * 0.5f;
                float v = (face.minV + face.maxV) * 0.5f;
                double depth = (face.x(glass, u, 0f) - frame.cameraX()) * viewX
                        + (face.y(glass, v, 0f) - frame.cameraY()) * viewY
                        + (face.z(glass, u, v, 0f) - frame.cameraZ()) * viewZ;
                ordered.add(new ColdFace(glass, face, frost, snow, seen, depth));
            }
        }
        // View-space Z is more negative farther from the eye. Both layers share one atlas and batch.
        ordered.sort(Comparator.comparingDouble(layer -> layer.depth));
        GL11.glPolygonOffset(0f, FROST_DEPTH_OFFSET_UNITS);
        mc.getTextureManager().bindTexture(FROST_ATLAS);
        tessellator.startDrawingQuads();
        for (ColdFace layer : ordered) {
            Face face = layer.face;
            if (layer.frost > MIN_ALPHA) {
                if (face.frostRim != 0 && !hasInlineFrost(mc, layer.glass, face)) {
                    drawFrost(tessellator, frame, layer.glass, face, layer.frost);
                }
                if (face.exposed || face.inside) {
                    spills(tessellator, frame, layer.glass, face, FROST_RIM, FROST_SPILL_DEPTH,
                            layer.frost * FROST_SPILL_OPACITY);
                }
            }
            if (layer.snow > MIN_ALPHA) snowRoof(tessellator, frame, layer.glass, face, layer.snow, layer.seen);
        }
        tessellator.draw();
    }

    private static boolean hasInlineFrost(Minecraft mc, GlassSurface glass, Face face) {
        return (GlassFaceHooks.supports(glass.block) || GlassFaceHooks.supportsPane(glass.block))
                && GlassFrostTextures.supports(GlassFrostTextures.baseIcon(glass.block, face.side.ordinal(),
                        mc.theWorld.getBlockMetadata(glass.x, glass.y, glass.z)));
    }

    private static final class ColdFace {
        final GlassSurface glass;
        final Face face;
        final float frost, snow, seen;
        final double depth;

        ColdFace(GlassSurface glass, Face face, float frost, float snow, float seen, double depth) {
            this.glass = glass;
            this.face = face;
            this.frost = frost;
            this.snow = snow;
            this.seen = seen;
            this.depth = depth;
        }
    }

    private static void drawFrost(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            float alpha) {
        float tileSize = 1f / ATLAS_COLUMNS;
        float tileHeight = tileSize * 0.5f;
        float s = face.frostRim % ATLAS_COLUMNS * tileSize;
        float t = face.frostRim / ATLAS_COLUMNS * tileHeight;
        float lift = 0f;
        if (face.side == ForgeDirection.UP) lift = TOP_FROST_LIFT;
        else if (!face.horizontal() && glass.block instanceof BlockStainedGlassPane) lift = GlassSurface.HALF_PANE;
        // Use block UVs even on a pane arm so its pixels line up with the rest of the window.
        decal(tessellator, frame, glass, face, lift, 0f, 0f, 1f, 1f, alpha, true, false,
                s, t, s + tileSize, t + tileHeight, face.frostLight, faceShade(face.side.offsetX, face.side.offsetY));
    }

    /** Vanilla directional shading for a block face. */
    private static float faceShade(int normalX, int normalY) {
        if (normalY != 0) return normalY > 0 ? 1f : 0.5f;
        return normalX != 0 ? 0.6f : 0.8f;
    }

    private float frostAlpha(Face face, float partial) {
        if (weather.rainingOn(face)) return 0f;
        float frost = mix(face.previousFrost, face.frost, partial);
        float outside = mix(face.previousOutside, face.outside, partial);
        return frost * (face.horizontal() ? outside * ROOF_FROST_OPACITY : mix(INSIDE_RIM_OPACITY, 1f, outside));
    }

    private static void drawPatterns(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Pass pass) {
        if (glass.solid || glass.sand <= MIN_ALPHA) return;
        for (Face face : glass.faces) {
            if (!face.visible) continue;
            float seen = pass.opacity(glass, face);
            if (seen <= 0f) continue;
            float lift = face.side.offsetY > 0 ? TOP_LIFT : PATTERN_LIFT;
            if (face.horizontal()) {
                if (face.exposed) {
                    decal(tessellator, frame, glass, face, SAND_FILM, lift, face.minU, face.minV, face.maxU,
                            face.maxV, glass.sand * SAND_TOP_OPACITY * seen, true);
                    float alpha = Math.min(1f, glass.sand / RIM_FADE_IN) * seen;
                    float depth = rimDepth(glass.sand) * ROOF_RIM_DEPTH;
                    rim(tessellator, frame, glass, face, SAND_RIM, TOP_LIFT, depth, 1f, 1f, alpha);
                    spills(tessellator, frame, glass, face, SAND_RIM, Math.min(depth, SPILL_MAX_DEPTH),
                            alpha * SPILL_OPACITY);
                }
                continue;
            }
            if (face.exposed || face.inside) {
                // Inside only fine dust gets through the frame: a thin, pale border, no film.
                if (face.exposed) {
                    decal(tessellator, frame, glass, face, SAND_FILM, lift, face.minU, face.minV, face.maxU,
                            face.maxV, glass.sand * SAND_FILM_OPACITY * seen, true);
                }
                float growth = glass.sand * (face.exposed ? 1f : INSIDE_SAND_GROWTH);
                float alpha = Math.min(1f, glass.sand / RIM_FADE_IN) * (face.exposed ? 1f : INSIDE_SAND_OPACITY) * seen;
                rim(tessellator, frame, glass, face, SAND_RIM, RIM_LIFT, rimDepth(growth),
                        SAND_SILL_DEPTH, SAND_LINTEL_DEPTH, alpha);
                spills(tessellator, frame, glass, face, SAND_RIM, Math.min(rimDepth(growth), SPILL_MAX_DEPTH),
                        alpha * SPILL_OPACITY);
            }
        }
    }

    /** A thin drift along the outer edges of the roof, creeping a little onto the tops beside it. */
    private static void snowRoof(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            float snow, float seen) {
        float drift = DRIFT_MIN_DEPTH + (DRIFT_MAX_DEPTH - DRIFT_MIN_DEPTH) * Math.min(1f, snow);
        float alpha = Math.min(1f, snow / DRIFT_FADE_IN) * seen * DRIFT_OPACITY;
        rim(tessellator, frame, glass, face, SNOW_DRIFT, TOP_FROST_LIFT, drift, 1f, 1f, alpha);
        spills(tessellator, frame, glass, face, SNOW_DRIFT, Math.min(drift, SPILL_MAX_DEPTH), alpha * SPILL_OPACITY);
    }

    private static float rimDepth(float level) {
        return RIM_MIN_DEPTH + (RIM_MAX_DEPTH - RIM_MIN_DEPTH) * Math.min(1f, level);
    }

    /** One strip along every window edge of the face; bottom and top depths are scaled. */
    private static void rim(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face, int sprite,
            float lift, float depth, float bottomScale, float topScale, float alpha) {
        if (alpha <= MIN_ALPHA) return;
        boolean flip = ((glass.x + glass.y + glass.z) & 1) != 0;
        float sideLimit = face.width() * 0.5f;
        float heightLimit = face.depth() * 0.5f;
        for (int i = 0; i < GlassSurface.RIM_EDGES.length; i++) {
            int edge = GlassSurface.RIM_EDGES[i];
            // Edges ease in and out as windows join or split, instead of popping.
            float level = mix(face.previousRimLevel[i], face.rimLevel[i], frame.partialTicks());
            if (level <= MIN_ALPHA) continue;
            float edgeDepth = edge == GlassSurface.RIM_BOTTOM ? Math.min(depth * bottomScale, heightLimit)
                    : edge == GlassSurface.RIM_TOP ? Math.min(depth * topScale, heightLimit)
                    : Math.min(depth, sideLimit);
            strip(tessellator, frame, glass, face, sprite, lift, edge, edgeDepth, alpha * level, flip);
        }
    }

    /**
     * Frost leaving the window: onto the wall block beside an edge (same plane),
     * onto the block across the corner in front of it (a sill, a reveal) and
     * around a corner onto the block diagonally beside it. Laid out in whole
     * texels like the rim; each texel column away from the glass is fainter.
     */
    private static void spills(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            int sprite, float depth, float alpha) {
        if ((face.coplanarSpill | face.cornerSpill | face.diagonalSpill) == 0 || alpha <= MIN_ALPHA) return;
        float tileSize = 1f / ATLAS_COLUMNS;
        float tileU = sprite % ATLAS_COLUMNS * tileSize;
        boolean frost = sprite == FROST_RIM;
        boolean cold = frost || sprite == SNOW_DRIFT;
        float tileHeight = cold ? tileSize * 0.5f : tileSize;
        float tileV = sprite / ATLAS_COLUMNS * tileHeight + (cold ? 0.5f : 0f);
        // The receiving terrain face may occupy the same depth as the spill.
        float lift = face.horizontal() ? TOP_LIFT : RIM_LIFT;
        boolean flip = ((glass.x + glass.y + glass.z) & 1) != 0;
        int texels = Math.max(1, Math.round(depth * TEXELS));
        int step = frost ? texels : 1;
        float shade = frost ? faceShade(face.side.offsetX, face.side.offsetY) : FULL;
        for (int i = 0; i < GlassSurface.RIM_EDGES.length; i++) {
            int edge = GlassSurface.RIM_EDGES[i];
            boolean corner = (face.cornerSpill & edge) != 0;
            if (!corner && (face.coplanarSpill & edge) == 0) continue;
            float level = mix(face.previousRimLevel[i], face.rimLevel[i], frame.partialTicks());
            if (alpha * level <= MIN_ALPHA) continue;
            boolean alongV = edge == GlassSurface.RIM_LEFT || edge == GlassSurface.RIM_RIGHT;
            boolean low = edge == GlassSurface.RIM_LEFT || edge == GlassSurface.RIM_BOTTOM;
            float at = alongV ? (low ? face.minU : face.maxU) : (low ? face.minV : face.maxV);
            float outward = low ? -1f : 1f;
            float alongMin = alongV ? face.minV : face.minU, alongMax = alongV ? face.maxV : face.maxU;
            // Off the wall face it lies on: the glass normal for a coplanar block, back across the edge for a corner.
            float ex = face.edgeStepX(i) * lift, ey = face.edgeStepY(i) * lift, ez = face.edgeStepZ(i) * lift;
            float spillShade = frost && corner ? faceShade(-face.edgeStepX(i), -face.edgeStepY(i)) : shade;
            tessellator.setBrightness(frost ? face.spillLight[i] : glass.light);
            for (int texel = 0; texel < texels; texel += step) {
                for (int k = 0; k < QUAD_CORNERS; k++) {
                    int column = texel + (k == 1 || k == 2 ? step : 0);
                    float from = column / TEXELS;
                    float fade = 1f - (frost ? column : texel) / (float) texels;
                    tessellator.setColorRGBA_F(spillShade, spillShade, spillShade, alpha * level * fade);
                    float alongPos = k >= 2 ? alongMax : alongMin;
                    float u, v, normal;
                    double offX = 0, offY = 0, offZ = 0;
                    if (corner) {
                        u = alongV ? at : alongPos;
                        v = alongV ? alongPos : at;
                        normal = Math.max(from, lift);
                        offX = -ex;
                        offY = -ey;
                        offZ = -ez;
                    } else {
                        float spread = at + outward * from;
                        u = alongV ? spread : alongPos;
                        v = alongV ? alongPos : spread;
                        normal = lift;
                    }
                    tessellator.addVertexWithUV(face.x(glass, u, normal) + offX - frame.cameraX(),
                            face.y(glass, v, normal) + offY - frame.cameraY(),
                            face.z(glass, u, v, normal) + offZ - frame.cameraZ(),
                            tileU + from * tileSize, tileV + texelRow(alongPos, flip) * tileHeight);
                }
            }
        }
        diagonals(tessellator, frame, glass, face, tileU, tileV, tileHeight, texels, alpha, lift, flip, frost, shade);
    }

    /** The corner patch on a diagonal block, including faces that turn into the reveal. */
    private static void diagonals(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            float tileU, float tileV, float tileHeight, int texels, float alpha, float lift, boolean flip,
            boolean frost, float shade) {
        if (face.diagonalSpill == 0) return;
        float tileSize = 1f / ATLAS_COLUMNS;
        int step = frost ? texels : 1;
        int vertices = frost ? CORNER_TRIANGLES.length : QUAD_CORNERS;
        for (int side = 0; side < 2; side++) {
            for (int end = 0; end < 2; end++) {
                float level = Math.min(mix(face.previousRimLevel[side], face.rimLevel[side], frame.partialTicks()),
                        mix(face.previousRimLevel[2 + end], face.rimLevel[2 + end], frame.partialTicks()));
                if (alpha * level <= MIN_ALPHA) continue;
                float cornerU = side == 0 ? face.minU : face.maxU, cornerV = end == 0 ? face.minV : face.maxV;
                float stepU = side == 0 ? -1f : 1f, stepV = end == 0 ? -1f : 1f;
                for (int mode = 0; mode < Face.DIAGONAL_FACES; mode++) {
                    int index = Face.diagonalIndex(mode, side, end);
                    if ((face.diagonalSpill & 1 << index) == 0) continue;
                    boolean wrapSide = mode == Face.SIDE_CORNER;
                    boolean wrapEnd = mode == Face.END_CORNER;
                    int edge = wrapSide ? side : wrapEnd ? 2 + end : -1;
                    float offX = edge < 0 ? 0f : -face.edgeStepX(edge) * lift;
                    float offY = edge < 0 ? 0f : -face.edgeStepY(edge) * lift;
                    float offZ = edge < 0 ? 0f : -face.edgeStepZ(edge) * lift;
                    float cornerShade = frost && edge >= 0
                            ? faceShade(-face.edgeStepX(edge), -face.edgeStepY(edge)) : shade;
                    tessellator.setBrightness(face.diagonalLight[index]);
                    for (int a = 0; a < texels; a += step) {
                        for (int b = 0; b < texels; b += step) {
                            for (int vertex = 0; vertex < vertices; vertex++) {
                                int k = frost ? CORNER_TRIANGLES[vertex] : vertex;
                                int column = a + (k == 1 || k == 2 ? step : 0);
                                int row = b + (k >= 2 ? step : 0);
                                float du = column / TEXELS;
                                float dv = row / TEXELS;
                                float fade = 1f - (frost ? Math.max(column, row) : Math.max(a, b)) / (float) texels;
                                tessellator.setColorRGBA_F(cornerShade, cornerShade, cornerShade, alpha * level * fade);
                                float u = cornerU + (wrapSide ? 0f : stepU * du);
                                float v = cornerV + (wrapEnd ? 0f : stepV * dv);
                                float normal = wrapSide ? Math.max(du, lift) : wrapEnd ? Math.max(dv, lift) : lift;
                                tessellator.addVertexWithUV(face.x(glass, u, normal) + offX - frame.cameraX(),
                                        face.y(glass, v, normal) + offY - frame.cameraY(),
                                        face.z(glass, u, v, normal) + offZ - frame.cameraZ(),
                                        tileU + Math.min(du, dv) * tileSize,
                                        tileV + texelRow(wrapEnd ? u : v, flip) * tileHeight);
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * A rim tile laid along one edge in whole texels: one tile texel per block
     * pixel, so the rim keeps square pixels. Tile x runs from the edge into the
     * pane (only the first {@code depth} of it shows), tile y follows the
     * position along the edge.
     */
    private static void strip(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            int sprite, float lift, int edge, float depth, float alpha, boolean flip) {
        float tileSize = 1f / ATLAS_COLUMNS;
        float tileU = sprite % ATLAS_COLUMNS * tileSize;
        boolean snow = sprite == SNOW_DRIFT;
        float tileHeight = snow ? tileSize * 0.5f : tileSize;
        float tileV = sprite / ATLAS_COLUMNS * tileHeight + (snow ? 0.5f : 0f);
        boolean vertical = edge == GlassSurface.RIM_LEFT || edge == GlassSurface.RIM_RIGHT;
        float limit = vertical ? face.width() : face.depth();
        float snapped = Math.min(limit, Math.max(1, Math.round(depth * TEXELS)) / TEXELS);
        float u0 = face.minU, u1 = face.maxU, v0 = face.minV, v1 = face.maxV;
        if (edge == GlassSurface.RIM_LEFT) u1 = u0 + snapped;
        else if (edge == GlassSurface.RIM_RIGHT) u0 = u1 - snapped;
        else if (edge == GlassSurface.RIM_BOTTOM) v1 = v0 + snapped;
        else v0 = v1 - snapped;
        float[] us = {u0, u1, u1, u0};
        float[] vs = {v0, v0, v1, v1};
        tessellator.setBrightness(glass.light);
        tessellator.setColorRGBA_F(1f, 1f, 1f, alpha);
        for (int corner = 0; corner < us.length; corner++) {
            float u = us[corner], v = vs[corner];
            float fromEdge = edge == GlassSurface.RIM_LEFT ? u - face.minU
                    : edge == GlassSurface.RIM_RIGHT ? face.maxU - u
                    : edge == GlassSurface.RIM_BOTTOM ? v - face.minV : face.maxV - v;
            vertex(tessellator, frame, glass, face, lift, !snow, u, v,
                    tileU + fromEdge * tileSize, tileV + texelRow(vertical ? v : u, flip) * tileHeight);
        }
    }

    /** Tile row for a block coordinate along an edge: one texel per pixel, mirrored on every other block. */
    private static float texelRow(float position, boolean flip) {
        float inBlock = position - (float) Math.floor(position);
        if (position > 0f && inBlock == 0f) inBlock = 1f;
        return flip ? 1f - inBlock : inBlock;
    }

    /** The fog patch of one breath, carried over onto the room-side faces of the glass blocks around. */
    private void drawBreath(Tessellator tessellator, RenderFrame frame, Breath breath) {
        Face face = breath.face;
        GlassSurface glass = breath.glass;
        if (!face.faces(glass, frame.cameraX(), frame.cameraY(), frame.cameraZ())) return;
        float age = breath.age + frame.partialTicks();
        float growth = Math.min(1f, age / BREATH_GROWTH_TICKS);
        float fade = 1f - Math.max(0f, (age - BREATH_FADE_START) / (breath.life - BREATH_FADE_START));
        float spread = 1f + BREATH_FAR_SPREAD * (1f - breath.strength);
        float radius = (BREATH_MIN_RADIUS + BREATH_RADIUS_GROWTH * growth) * spread;
        float center = breath.v + BREATH_RISE * age / breath.life;
        float opacity = (breath.cold ? COLD_BREATH_OPACITY : BREATH_OPACITY) * breath.strength
                * growth * fade * fade;
        float height = radius * BREATH_ASPECT;
        for (int du = -1; du <= 1; du++) {
            for (int dv = -1; dv <= 1; dv++) {
                GlassSurface target = du == 0 && dv == 0 ? glass : weather.besides(glass, face, du, dv);
                if (target == null) continue;
                Face onto = target == glass ? face : target.matching(face);
                if (onto == null || !onto.inside) continue;
                float u = breath.u - du, v = center - dv;
                if (u + radius <= onto.minU || u - radius >= onto.maxU
                        || v + height <= onto.minV || v - height >= onto.maxV) continue;
                decal(tessellator, frame, target, onto, BREATH, DROP_LIFT,
                        u - radius, v - height, u + radius, v + height, opacity, true);
            }
        }
    }

    private static void drawDrop(Tessellator tessellator, RenderFrame frame, Drop drop, float opacity) {
        float u = rainGrid(drop.u);
        float v = rainGrid(mix(drop.previousV, drop.v, frame.partialTicks()));
        float alpha = drop.opacity * opacity * Math.min(1f, (drop.age + frame.partialTicks()) / 6f);
        int sprite = drop.sprite;
        if (drop.glass.solid) {
            // A bead creeping down rough stone: no glossy streak behind it.
            rainDecal(tessellator, frame, drop.glass, drop.face, sprite, DROP_LIFT, u, v, RAIN_TILE_RADIUS,
                    alpha * WET_OPACITY, true, WET_SHADE);
            return;
        }
        if (drop.age >= drop.wait && drop.edgeWait == 0) {
            sprite = sprite == 2 ? LARGE_STREAM : SMALL_STREAM;
        }
        rainDecal(tessellator, frame, drop.glass, drop.face, sprite, DROP_LIFT, u, v, RAIN_TILE_RADIUS, alpha, true);
    }

    private static void drawEdgeDrop(Tessellator tessellator, RenderFrame frame, EdgeDrop drop, float opacity) {
        float partial = frame.partialTicks();
        float v = mix(drop.previousV, drop.v, partial);
        float lift = mix(drop.previousLift, drop.lift, partial);
        float alpha = drop.opacity * opacity * Math.min(1f, (drop.age + partial) / 4f);
        int sprite = drop.water >= 3 || drop.age >= drop.hangTicks / 2 ? LARGE_RIM_DROP : SMALL_RIM_DROP;
        if (drop.falling && v < -0.17f) {
            sprite = FALLING_DROP;
            alpha *= Math.min(1f, (EdgeDrop.MAX_FALL + v) / 0.35f);
        }
        rainDecal(tessellator, frame, drop.glass, drop.face, sprite, lift, rainGrid(drop.u), v,
                RAIN_TILE_RADIUS, alpha, false, drop.glass.solid ? WET_SHADE : FULL);
    }

    private static void drawImpact(Tessellator tessellator, RenderFrame frame, Impact impact, float opacity) {
        float progress = (impact.age + frame.partialTicks()) / Impact.LIFE;
        if (impact.splash && progress < 0.65f) {
            float radius = 0.07f + progress * 0.2f;
            rainDecal(tessellator, frame, impact.glass, impact.face, RING, TOP_LIFT,
                    impact.u, impact.v, radius, opacity * 0.66f * (1f - progress / 0.65f), true);
            for (int i = 0; i < 4; i++) {
                float u = impact.u + (i == 0 ? -radius : i == 1 ? radius : 0f);
                float v = impact.v + (i == 2 ? -radius : i == 3 ? radius : 0f);
                float height = 0.09f * (float) Math.sin(progress * Math.PI / 0.65) + TOP_LIFT;
                rainDecal(tessellator, frame, impact.glass, impact.face, 0, height,
                        u, v, RAIN_TILE_RADIUS * 0.53f, opacity * (1f - progress), false);
            }
        }
        if (impact.outlet != null) {
            float travel = Math.max(0f, (progress - 0.2f) / 0.8f);
            float u = mix(impact.u, impact.edgeU, travel);
            float v = mix(impact.v, impact.edgeV, travel);
            rainDecal(tessellator, frame, impact.glass, impact.face, 0, TOP_LIFT,
                    u, v, RAIN_TILE_RADIUS, opacity * 0.61f, true);
        }
    }

    private static void drawFlake(Tessellator tessellator, RenderFrame frame, Flake flake, Sprite sprite, float opacity) {
        if (sprite == null) return;
        float age = flake.age + frame.partialTicks();
        float alpha = opacity * Math.min(Math.min(age / 4f, 1f), (flake.life - age) / Flake.FADE_TICKS);
        float lift = flake.face.horizontal() ? TOP_LIFT : DROP_LIFT;
        decal(tessellator, frame, flake.glass, flake.face, lift,
                flake.u - flake.size, flake.v - flake.size, flake.u + flake.size, flake.v + flake.size,
                alpha, true, true, sprite.u(0f), sprite.v(0f), sprite.u(1f), sprite.v(1f), flake.glass.light, FULL);
    }

    private static void decal(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            int sprite, float lift, float u0, float v0, float u1, float v1, float alpha, boolean clip) {
        decal(tessellator, frame, glass, face, sprite, lift, u0, v0, u1, v1, alpha, clip, FULL);
    }

    private static void decal(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            int sprite, float lift, float u0, float v0, float u1, float v1, float alpha, boolean clip, float shade) {
        float tileSize = 1f / ATLAS_COLUMNS;
        float tileU = sprite % ATLAS_COLUMNS * tileSize;
        float tileV = sprite / ATLAS_COLUMNS * tileSize;
        decal(tessellator, frame, glass, face, lift, u0, v0, u1, v1, alpha, clip, true,
                tileU, tileV, tileU + tileSize, tileV + tileSize, glass.light, shade);
    }

    private static void rainDecal(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            int sprite, float lift, float u, float v, float radius, float alpha, boolean clip) {
        rainDecal(tessellator, frame, glass, face, sprite, lift, u, v, radius, alpha, clip, FULL);
    }

    private static void rainDecal(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            int sprite, float lift, float u, float v, float radius, float alpha, boolean clip, float shade) {
        decal(tessellator, frame, glass, face, sprite, lift, u - radius, v - radius, u + radius, v + radius,
                alpha, clip, shade);
    }

    /** {@code shade} darkens the sprite: water on stone reads as a damp spot, not a highlight. */
    private static void decal(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            float lift, float u0, float v0, float u1, float v1, float alpha, boolean clip, boolean extendEdges,
            float minU, float minV, float maxU, float maxV, int light, float shade) {
        if (alpha <= MIN_ALPHA) return;
        float left = clip ? Math.max(u0, face.minU) : u0;
        float right = clip ? Math.min(u1, face.maxU) : u1;
        float bottom = clip ? Math.max(v0, face.minV) : v0;
        float top = clip ? Math.min(v1, face.maxV) : v1;
        if (left >= right || bottom >= top) return;

        float s0 = mix(minU, maxU, (left - u0) / (u1 - u0));
        float s1 = mix(minU, maxU, (right - u0) / (u1 - u0));
        float t0 = mix(minV, maxV, (v1 - top) / (v1 - v0));
        float t1 = mix(minV, maxV, (v1 - bottom) / (v1 - v0));
        tessellator.setBrightness(light);
        tessellator.setColorRGBA_F(shade, shade, shade, alpha);
        vertex(tessellator, frame, glass, face, lift, extendEdges, left, bottom, s0, t1);
        vertex(tessellator, frame, glass, face, lift, extendEdges, right, bottom, s1, t1);
        vertex(tessellator, frame, glass, face, lift, extendEdges, right, top, s1, t0);
        vertex(tessellator, frame, glass, face, lift, extendEdges, left, top, s0, t0);
    }

    /**
     * Raised decals extend at free edges to meet across a glass corner.
     */
    private static void vertex(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            float lift, boolean extendEdges, float u, float v, float s, float t) {
        if (extendEdges && lift > 0f && glass.shape == 0 && !glass.solid && face.side != ForgeDirection.DOWN) {
            int freeEdges = face.frostRim & ~(face.coplanarSpill | face.cornerSpill);
            if (u <= face.minU && (freeEdges & GlassSurface.RIM_LEFT) != 0) u -= face.horizontal() ? RIM_LIFT : lift;
            else if (u >= face.maxU && (freeEdges & GlassSurface.RIM_RIGHT) != 0) u += face.horizontal() ? RIM_LIFT : lift;
            if (v <= face.minV && (freeEdges & GlassSurface.RIM_BOTTOM) != 0) v -= face.horizontal() ? RIM_LIFT : lift;
            // Raised top decals use the larger lift.
            else if (v >= face.maxV && (freeEdges & GlassSurface.RIM_TOP) != 0) v += face.horizontal() ? RIM_LIFT : TOP_LIFT;
        }
        tessellator.addVertexWithUV(face.x(glass, u, lift) - frame.cameraX(),
                face.y(glass, v, lift) - frame.cameraY(), face.z(glass, u, v, lift) - frame.cameraZ(), s, t);
    }

    private static float mix(float start, float end, float progress) {
        return start + (end - start) * progress;
    }

    private static float rainGrid(float position) {
        return Math.round(position / RAIN_PIXEL) * RAIN_PIXEL;
    }
}
