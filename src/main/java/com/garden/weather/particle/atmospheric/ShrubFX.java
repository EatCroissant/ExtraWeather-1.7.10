package com.garden.weather.particle.atmospheric;

import com.garden.weather.particle.*;
import com.garden.weather.particle.atmospheric.*;
import com.garden.weather.particle.dust.*;
import com.garden.weather.particle.fog.*;
import com.garden.weather.particle.marker.*;
import com.garden.weather.particle.rain.*;
import com.garden.weather.particle.snow.*;
import com.garden.weather.particle.water.*;

import com.garden.weather.ModConfig;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDeadBush;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Перекати-пол: кувыркающийся крест из квадр с текстурой поверхностного блока. */
@SideOnly(Side.CLIENT)
public class ShrubFX extends WeatherParticle {

    @Override
    protected WeatherKind weatherKind() {
        return WeatherKind.SAND;
    }
    private final IIcon icon;
    private float roll;

    public ShrubFX(World world, double x, double y, double z) {
        super(world, x, y, z, 0.4f);
        this.particleMaxAge = 400;
        // ветер бурит перекати-поле в общем направлении области
        float[] w = com.garden.weather.client.wind.WindField.wind(
                x, z, (float) (ModConfig.Sand.windStrength * ModConfig.Sand.windMultiplier
                        * ModConfig.Shrub.windMultiplier));
        this.motionX = w[0];
        this.motionZ = w[1];
        this.motionY = ModConfig.Sand.spawnOnGround ? 0.1 : 0.0;
        this.roll = world.rand.nextFloat() * (float) Math.PI * 2;
        this.particleRed = this.particleGreen = this.particleBlue = 1.0f;

        int bx = (int) x;
        int bz = (int) z;
        int surface = world.getPrecipitationHeight(bx, bz);
        int top = Math.max(0, surface - 1);
        Block block = null;
        int blockY = top;
        // Heightmap semantics differ for non-colliding vegetation. Search a
        // small surface band so dead bushes and tall grass are not replaced
        // by the sand block below them.
        for (int candidateY = surface + 1; candidateY >= Math.max(0, surface - 2);
                candidateY--) {
            Block candidate = world.getBlock(bx, candidateY, bz);
            if (isShrub(candidate)) {
                block = candidate;
                blockY = candidateY;
                break;
            }
        }
        if (block == null) {
            block = world.getBlock(bx, top, bz);
        }
        String blockName = block.getUnlocalizedName().toLowerCase(java.util.Locale.ROOT);
        boolean shrub = isShrub(block) || blockName.contains("deadbush")
                || blockName.contains("shrub") || blockName.contains("grass");
        if (!shrub) {
            // Never render sand, stone, or any other surface block as a
            // tumbleweed. The source point must contain actual vegetation.
            this.setDead();
            this.icon = null;
            return;
        }
        this.icon = block.getIcon(world, bx, blockY, bz, 0);
        if (this.icon == null) {
            this.setDead();
        }
        // ShrubParticle 1.20 тинтует травяные варианты цветом травы биома
        // (текстура травы оттеночная, без тинта была бы серой)
        if (block instanceof net.minecraft.block.BlockTallGrass
                || block instanceof net.minecraft.block.BlockDoublePlant) {
            int grass = world.getBiomeGenForCoords(bx, bz)
                    .getBiomeGrassColor(bx, blockY, bz);
            this.setRGB(((grass >>> 16) & 0xFF) / 255f,
                    ((grass >>> 8) & 0xFF) / 255f,
                    (grass & 0xFF) / 255f);
        }
    }

    private static boolean isShrub(Block block) {
        return block instanceof BlockDeadBush
                || block instanceof BlockTallGrass
                || block instanceof BlockDoublePlant;
    }

    @Override
    public boolean usesBlockAtlas() {
        // иконки блоков живут в атласе блоков, а не в динамическом атласе мода
        return true;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.isDead) return;
        this.roll += ModConfig.Shrub.rotationAmount;

        Block below = this.worldObj.getBlock((int) this.posX, (int) (this.posY - 0.1), (int) this.posZ);
        if (below.isOpaqueCube()) {
            this.motionY = ModConfig.Shrub.bounciness;
        } else {
            this.motionY -= ModConfig.Shrub.gravity * 0.1;
        }
    }

    @Override
    public void renderParticle(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
        if (this.icon == null) return;
        // подменяем uv на координаты иконки в атласе блоков
        float[] saved = this.uv;
        this.uv = new float[]{
                this.icon.getMinU(), this.icon.getMinV(),
                this.icon.getMaxU(), this.icon.getMaxV()};
        // перекати-поле — крест квадов 2×size (1×1 блок при size=0.5)
        renderCross(tes, partialTicks, this.particleScale, this.particleScale, this.roll);
        this.uv = saved;
    }
}
