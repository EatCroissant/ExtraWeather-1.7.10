package com.garden.weather.particle.atmospheric;

import com.garden.weather.client.wind.WindVector;
import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.Rgb;
import com.garden.weather.particle.render.Sprite;
import com.garden.weather.particle.render.TextureLayer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDeadBush;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.util.IIcon;
import net.minecraft.world.biome.BiomeGenBase;

import java.util.Locale;

/** Tumbleweed: a tumbling cross of quads textured with the vegetation it was torn from. */
@SideOnly(Side.CLIENT)
public class ShrubFX extends Particle {

    /** Cross of 2 x scale quads: 0.8 blocks. */
    private static final float SCALE = 0.4f;
    private static final int MAX_AGE = 400;
    private static final double GROUND_HOP = 0.1;
    private static final double NO_LIFT = 0.0;
    private static final float FULL_TURN = (float) (Math.PI * 2.0);
    /** Vegetation is searched from one block above the heightmap to two below. */
    private static final int SEARCH_ABOVE = 1;
    private static final int SEARCH_BELOW = 2;
    private static final int ICON_SIDE = 0;
    /** Bounces once the bottom is this close to the surface. */
    private static final double GROUND_PROBE = 0.1;
    /** Config gravity is per second-ish; scaled to a per-tick pull. */
    private static final double GRAVITY_SCALE = 0.1;
    private static final String[] SHRUB_NAME_HINTS = { "deadbush", "shrub", "grass" };

    private final Sprite icon;
    private float roll;

    public ShrubFX(ParticleEnvironment env, double x, double y, double z) {
        super(env, x, y, z, SCALE);
        this.maxAge = MAX_AGE;
        WindVector wind = env.wind().sample(x, z, (float) (settings.sand().windStrength()
                * settings.sand().windMultiplier() * settings.shrub().windMultiplier()));
        this.motionX = wind.x();
        this.motionZ = wind.z();
        this.motionY = settings.sand().spawnOnGround() ? GROUND_HOP : NO_LIFT;
        this.roll = env.random().nextFloat() * FULL_TURN;
        this.icon = findVegetation(floor(x), floor(z));
        this.sprite = icon;
        if (icon == null) kill();
    }

    /**
     * Spawn-time block read. The heightmap is ambiguous for non-colliding
     * plants, so a small band is searched; a tumbleweed never takes the
     * texture of sand or stone.
     */
    private Sprite findVegetation(int bx, int bz) {
        int surface = env.view().surface(bx, bz);
        if (surface < 0) return null;
        for (int y = surface + SEARCH_ABOVE; y >= Math.max(0, surface - SEARCH_BELOW); y--) {
            Block block = env.block(bx, y, bz);
            if (!isShrub(block)) continue;
            IIcon blockIcon = block.getIcon(env.world(), bx, y, bz, ICON_SIDE);
            if (blockIcon == null) return null;
            if (block instanceof BlockTallGrass || block instanceof BlockDoublePlant) tintAsGrass(bx, y, bz);
            return Sprite.of(blockIcon);
        }
        return null;
    }

    /** Grass textures are grey and tinted by the biome, like the 1.20 ShrubParticle. */
    private void tintAsGrass(int bx, int by, int bz) {
        BiomeGenBase biome = env.view().biome(bx, bz);
        if (biome == null) return;
        int grass = biome.getBiomeGrassColor(bx, by, bz);
        setColor(Rgb.red(grass), Rgb.green(grass), Rgb.blue(grass));
    }

    private static boolean isShrub(Block block) {
        if (block instanceof BlockDeadBush || block instanceof BlockTallGrass || block instanceof BlockDoublePlant) {
            return true;
        }
        String name = block.getUnlocalizedName().toLowerCase(Locale.ROOT);
        for (String hint : SHRUB_NAME_HINTS) {
            if (name.contains(hint)) return true;
        }
        return false;
    }

    @Override
    public ParticleKind kind() {
        return ParticleKind.SAND;
    }

    @Override
    public TextureLayer textureLayer() {
        return TextureLayer.BLOCKS;
    }

    @Override
    public void update() {
        super.update();
        if (isDead()) return;
        roll += settings.shrub().rotationAmount();
        int surface = env.view().surface(floor(x), floor(z));
        if (surface >= 0 && y - GROUND_PROBE < surface) {
            motionY = settings.shrub().bounciness();
        } else {
            motionY -= settings.shrub().gravity() * GRAVITY_SCALE;
        }
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        if (!beginQuad(quads, 1.0f)) return;
        quads.cross(relX(frame), relY(frame), relZ(frame), scale, scale, roll, sprite);
    }
}
