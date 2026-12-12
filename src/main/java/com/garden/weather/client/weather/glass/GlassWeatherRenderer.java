package com.garden.weather.client.weather.glass;

import com.garden.weather.client.render.stage.BeforeTranslucentRenderer;
import com.garden.weather.client.render.stage.WorldRenderStages;
import com.garden.weather.client.weather.glass.GlassSurface.Face;
import com.garden.weather.client.weather.glass.GlassWeather.Breath;
import com.garden.weather.client.weather.glass.GlassWeather.Drop;
import com.garden.weather.client.weather.glass.GlassWeather.EdgeDrop;
import com.garden.weather.client.weather.glass.GlassWeather.Flake;
import com.garden.weather.client.weather.glass.GlassWeather.Impact;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.Sprite;
import com.garden.weather.particle.render.SpriteSet;
import com.garden.weather.particle.render.TextureLayer;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import org.lwjgl.opengl.GL11;

import java.util.Collection;

/**
 * Draws the decals in world space. Decals on faces turned away from the camera
 * lie behind the glass, so they are drawn before translucent terrain and the
 * pane blends over them; decals facing the camera are drawn after it.
 */
public final class GlassWeatherRenderer implements BeforeTranslucentRenderer {
    private static final ResourceLocation ATLAS =
            new ResourceLocation("particlerain", "textures/glass/weather.png");
    private static final ResourceLocation RAIN_ATLAS =
            new ResourceLocation("particlerain", "textures/glass/rain.png");
    private static final int ATLAS_COLUMNS = 4;
    private static final float RAIN_PIXEL = 1f / 16f;
    private static final float RAIN_TILE_RADIUS = 4f * RAIN_PIXEL;
    private static final float PATTERN_LIFT = 0.002f;
    private static final float RIM_LIFT = 0.003f;
    private static final float DROP_LIFT = 0.004f;
    private static final float TOP_LIFT = 0.016f;
    private static final float MIN_ALPHA = 1f / 255f;
    /** Atlas tile of the snow banked on top of the glass. */
    private static final int SNOW_DRIFT = 7;
    private static final int SMALL_STREAM = 3;
    private static final int LARGE_STREAM = 4;
    private static final int RING = 5;
    private static final int SMALL_RIM_DROP = 6;
    private static final int LARGE_RIM_DROP = 7;
    private static final int FALLING_DROP = 8;
    private static final int FROST = 0;
    private static final int BREATH = 12;
    private static final int FROST_RIM = 13;
    private static final int SAND_RIM = 14;
    private static final int SAND_FILM = 15;
    private static final int PATTERN_VARIANTS = 3;
    /** Snow on a glass roof: a thin bank along the outer edges, from the first to the full level, blocks. */
    private static final float DRIFT_MIN_DEPTH = 0.05f;
    private static final float DRIFT_MAX_DEPTH = 0.16f;
    /** Sand on a glass roof: a band along the outer edges, this share of the side rim depth (the grains fill only a third of the tile). */
    private static final float SAND_ROOF_DEPTH = 0.8f;
    /** The drift reaches full opacity at this roof snow level, then only grows deeper. */
    private static final float DRIFT_FADE_IN = 0.25f;
    /** Water on stone: darker and fainter than on glass, never a bright stream. */
    private static final float WET_SHADE = 0.55f;
    private static final float WET_OPACITY = 0.7f;
    /** Frost below this level leaves the pane clear; the pattern covers the rest of the range. */
    private static final float FROST_PATTERN_START = 0.2f;
    /** Decals behind the glass when they cannot be drawn under it (no translucent stage). */
    private static final float SEEN_THROUGH_OPACITY = 0.45f;
    private static final float FULL = 1f;
    /** The rim on the room side of a window: condensation, not the outer frost. */
    private static final float INSIDE_RIM_OPACITY = 0.45f;
    /** The inside rim stops growing at this share of the outer rim depth. */
    private static final float INSIDE_RIM_GROWTH = 0.55f;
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
    private static final float SPILL_OPACITY = 0.85f;

    private final GlassWeather weather;
    private final SpriteSet snow;
    private final WeatherSettings settings;
    private final WorldRenderStages stages;

    public GlassWeatherRenderer(GlassWeather weather, SpriteSet snow, WeatherSettings settings,
            WorldRenderStages stages) {
        this.weather = weather;
        this.snow = snow;
        this.settings = settings;
        this.stages = stages;
    }

    @Override
    public void renderBeforeTranslucent(float partialTicks) {
        render(partialTicks, false, true, true, FULL);
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (stages.beforeTranslucentRan()) {
            render(event.partialTicks, true, false, false, FULL);
        } else {
            render(event.partialTicks, true, true, true, SEEN_THROUGH_OPACITY);
        }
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

    private void render(float partialTicks, boolean front, boolean back, boolean solids, float backOpacity) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.renderViewEntity == null) return;
        Collection<GlassSurface> surfaces = weather.surfaces(mc.theWorld);
        if (surfaces.isEmpty()) return;

        RenderFrame frame = new RenderFrame(mc.renderViewEntity, partialTicks);
        Pass pass = new Pass(frame, front, back, solids, backOpacity);
        Tessellator tessellator = Tessellator.instance;
        mc.getTextureManager().bindTexture(ATLAS);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, MIN_ALPHA);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDepthMask(false);
        mc.entityRenderer.enableLightmap(partialTicks);
        try {
            tessellator.startDrawingQuads();
            for (GlassSurface glass : surfaces) {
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
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1f);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glColor4f(1f, 1f, 1f, 1f);
        }
    }

    private static void drawPatterns(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Pass pass) {
        if (glass.solid) return;
        float partial = frame.partialTicks();
        for (Face face : glass.faces) {
            if (!face.visible) continue;
            float seen = pass.opacity(glass, face);
            if (seen <= 0f) continue;
            float frost = mix(face.previousFrost, face.frost, partial);
            if (frost <= MIN_ALPHA && glass.sand <= MIN_ALPHA && glass.roofSnow <= MIN_ALPHA) continue;
            // 1 out in the weather, 0 under a roof; eased, so a new roof or a removed one fades over seconds.
            float outside = mix(face.previousOutside, face.outside, partial);
            int variant = Math.floorMod(glass.x * 17 + glass.y * 11 + glass.z * 29 + face.side.ordinal(),
                    PATTERN_VARIANTS);
            float lift = face.side.offsetY > 0 ? TOP_LIFT : PATTERN_LIFT;
            if (outside > MIN_ALPHA && frost > FROST_PATTERN_START) {
                float coverage = (frost - FROST_PATTERN_START) / (1f - FROST_PATTERN_START);
                decal(tessellator, frame, glass, face, FROST + variant, lift,
                        face.minU, face.minV, face.maxU, face.maxV, coverage * outside * seen, true);
            }
            if (face.side == ForgeDirection.UP && face.exposed && glass.roofSnow > MIN_ALPHA) {
                snowRoof(tessellator, frame, glass, face, glass.roofSnow, seen);
            }
            if (face.horizontal()) {
                if (face.exposed && glass.sand > MIN_ALPHA) {
                    decal(tessellator, frame, glass, face, SAND_FILM, lift, face.minU, face.minV, face.maxU,
                            face.maxV, glass.sand * SAND_TOP_OPACITY * seen, true);
                    float alpha = Math.min(1f, glass.sand / RIM_FADE_IN) * seen;
                    float depth = rimDepth(glass.sand) * SAND_ROOF_DEPTH;
                    rim(tessellator, frame, glass, face, SAND_RIM, TOP_LIFT, depth, 1f, 1f, alpha);
                    spills(tessellator, frame, glass, face, SAND_RIM, Math.min(depth, SPILL_MAX_DEPTH),
                            alpha * SPILL_OPACITY);
                }
                continue;
            }
            if (frost > MIN_ALPHA) {
                // Outside the frost grows from the frame into the pane; inside it stays a thin, pale border.
                float growth = frost * mix(INSIDE_RIM_GROWTH, 1f, outside);
                float alpha = Math.min(1f, frost / RIM_FADE_IN) * mix(INSIDE_RIM_OPACITY, 1f, outside) * seen;
                float depth = rimDepth(growth);
                rim(tessellator, frame, glass, face, FROST_RIM, RIM_LIFT, depth, 1f, 1f, alpha);
                spills(tessellator, frame, glass, face, FROST_RIM, Math.min(depth, SPILL_MAX_DEPTH),
                        alpha * SPILL_OPACITY);
            }
            if ((face.exposed || face.inside) && glass.sand > MIN_ALPHA) {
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
        float alpha = Math.min(1f, snow / DRIFT_FADE_IN) * seen;
        rim(tessellator, frame, glass, face, SNOW_DRIFT, TOP_LIFT, drift, 1f, 1f, alpha);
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
     * Frost leaving the window: onto the wall block beside an edge (same plane)
     * or onto the block across the corner in front of it (a sill, a reveal).
     * The dense side of the rim tile sits on the shared edge.
     */
    private static void spills(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            int sprite, float depth, float alpha) {
        if ((face.coplanarSpill | face.cornerSpill) == 0 || alpha <= MIN_ALPHA) return;
        float tileSize = 1f / ATLAS_COLUMNS;
        float tileU = sprite % ATLAS_COLUMNS * tileSize;
        float tileV = sprite / ATLAS_COLUMNS * tileSize;
        boolean flip = ((glass.x + glass.y + glass.z) & 1) != 0;
        tessellator.setBrightness(glass.light);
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
            // Off the wall face it lies on: the glass normal for a coplanar block, back across the edge for a corner.
            float ex = face.edgeStepX(i) * RIM_LIFT, ey = face.edgeStepY(i) * RIM_LIFT, ez = face.edgeStepZ(i) * RIM_LIFT;
            for (int k = 0; k < 4; k++) {
                float across = k == 1 || k == 2 ? 1f : 0f;
                float along = k >= 2 ? 1f : 0f;
                float alongPos = alongV ? mix(face.minV, face.maxV, along) : mix(face.minU, face.maxU, along);
                float u, v, normal;
                double offX = 0, offY = 0, offZ = 0;
                if (corner) {
                    u = alongV ? at : alongPos;
                    v = alongV ? alongPos : at;
                    normal = across * depth;
                    offX = -ex;
                    offY = -ey;
                    offZ = -ez;
                } else {
                    float spread = at + outward * across * depth;
                    u = alongV ? spread : alongPos;
                    v = alongV ? alongPos : spread;
                    normal = RIM_LIFT;
                }
                float t = flip ? 1f - along : along;
                // Thins out away from the glass: full at the shared edge, gone at the far side.
                tessellator.setColorRGBA_F(1f, 1f, 1f, alpha * level * (1f - across));
                tessellator.addVertexWithUV(face.x(glass, u, normal) + offX - frame.cameraX(),
                        face.y(glass, v, normal) + offY - frame.cameraY(),
                        face.z(glass, u, v, normal) + offZ - frame.cameraZ(),
                        tileU + across * tileSize, tileV + t * tileSize);
            }
        }
    }

    /**
     * A rim tile laid along one edge: tile x runs from the edge into the pane
     * (stretched to {@code depth}), tile y runs along the edge.
     */
    private static void strip(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            int sprite, float lift, int edge, float depth, float alpha, boolean flip) {
        float tileSize = 1f / ATLAS_COLUMNS;
        float tileU = sprite % ATLAS_COLUMNS * tileSize;
        float tileV = sprite / ATLAS_COLUMNS * tileSize;
        boolean vertical = edge == GlassSurface.RIM_LEFT || edge == GlassSurface.RIM_RIGHT;
        float u0 = face.minU, u1 = face.maxU, v0 = face.minV, v1 = face.maxV;
        if (edge == GlassSurface.RIM_LEFT) u1 = u0 + depth;
        else if (edge == GlassSurface.RIM_RIGHT) u0 = u1 - depth;
        else if (edge == GlassSurface.RIM_BOTTOM) v1 = v0 + depth;
        else v0 = v1 - depth;
        float[] us = {u0, u1, u1, u0};
        float[] vs = {v0, v0, v1, v1};
        tessellator.setBrightness(glass.light);
        tessellator.setColorRGBA_F(1f, 1f, 1f, alpha);
        for (int corner = 0; corner < us.length; corner++) {
            float across = vertical ? (us[corner] == u0 ? 0f : 1f) : (vs[corner] == v0 ? 0f : 1f);
            float along = vertical ? (vs[corner] == v0 ? 0f : 1f) : (us[corner] == u0 ? 0f : 1f);
            boolean fromLow = edge == GlassSurface.RIM_LEFT || edge == GlassSurface.RIM_BOTTOM;
            float s = fromLow ? across : 1f - across;
            float t = flip ? 1f - along : along;
            vertex(tessellator, frame, glass, face, lift, us[corner], vs[corner],
                    tileU + s * tileSize, tileV + t * tileSize);
        }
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
                alpha, true, sprite.u(0f), sprite.v(0f), sprite.u(1f), sprite.v(1f), FULL);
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
        decal(tessellator, frame, glass, face, lift, u0, v0, u1, v1, alpha, clip,
                tileU, tileV, tileU + tileSize, tileV + tileSize, shade);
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
            float lift, float u0, float v0, float u1, float v1, float alpha, boolean clip,
            float minU, float minV, float maxU, float maxV, float shade) {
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
        tessellator.setBrightness(glass.light);
        tessellator.setColorRGBA_F(shade, shade, shade, alpha);
        vertex(tessellator, frame, glass, face, lift, left, bottom, s0, t1);
        vertex(tessellator, frame, glass, face, lift, right, bottom, s1, t1);
        vertex(tessellator, frame, glass, face, lift, right, top, s1, t0);
        vertex(tessellator, frame, glass, face, lift, left, top, s0, t0);
    }

    /**
     * A decal corner. On the outer edges of a glass cube the decal reaches past
     * the edge by its lift, so the decals of two faces meet at the corner
     * instead of leaving a slit of bare glass frame between them; side decals
     * reach up to the top decals, which lie higher.
     */
    private static void vertex(Tessellator tessellator, RenderFrame frame, GlassSurface glass, Face face,
            float lift, float u, float v, float s, float t) {
        if (glass.shape == 0 && !glass.solid && face.side != ForgeDirection.DOWN) {
            if (u <= face.minU && (face.frostRim & GlassSurface.RIM_LEFT) != 0) u -= lift;
            else if (u >= face.maxU && (face.frostRim & GlassSurface.RIM_RIGHT) != 0) u += lift;
            if (v <= face.minV && (face.frostRim & GlassSurface.RIM_BOTTOM) != 0) v -= lift;
            // Up to the snow and frost on the top, which float higher than the side decals.
            else if (v >= face.maxV && (face.frostRim & GlassSurface.RIM_TOP) != 0) v += face.horizontal() ? lift : TOP_LIFT;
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
