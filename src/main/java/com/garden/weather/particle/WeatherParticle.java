package com.garden.weather.particle;

import com.garden.weather.particle.*;
import com.garden.weather.particle.atmospheric.*;
import com.garden.weather.particle.dust.*;
import com.garden.weather.particle.fog.*;
import com.garden.weather.particle.marker.*;
import com.garden.weather.particle.rain.*;
import com.garden.weather.particle.snow.*;
import com.garden.weather.particle.water.*;

import com.garden.weather.ModConfig;
import com.garden.weather.ExtraWeather;
import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.client.debug.ParticleTraceDatabase;
import com.garden.weather.particle.marker.FogMarker;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Базовая погодная частица: слой 1 (атлас блоков) + particleIcon,
 * счётчики, плавное появление/исчезание, удаление за радиусом и при смене биома.
 */
@SideOnly(Side.CLIENT)
public abstract class WeatherParticle extends EntityFX {
    public enum WeatherKind { OTHER, RAIN, SNOW, SAND, FOG }
    private static final int DEBUG_CAPACITY = 4096;
    private static int nextDebugId;
    private static final int[] DEBUG_ID = new int[DEBUG_CAPACITY];
    private static final double[] DEBUG_START_X = new double[DEBUG_CAPACITY];
    private static final double[] DEBUG_START_Y = new double[DEBUG_CAPACITY];
    private static final double[] DEBUG_START_Z = new double[DEBUG_CAPACITY];
    private static final double[] DEBUG_END_X = new double[DEBUG_CAPACITY];
    private static final double[] DEBUG_END_Y = new double[DEBUG_CAPACITY];
    private static final double[] DEBUG_END_Z = new double[DEBUG_CAPACITY];
    private static final String[] DEBUG_TYPE = new String[DEBUG_CAPACITY];
    private static final boolean[] DEBUG_ACTIVE = new boolean[DEBUG_CAPACITY];
    private static long debugTick;

    protected final int debugId;
    private final long traceSpawnTick;
    private final double tracePlayerX;
    private final double tracePlayerZ;
    private final double traceStartX;
    private final double traceStartY;
    private final double traceStartZ;
    protected float targetAlpha = 1.0f;
    protected boolean fadingOut;
    protected float biomeTemp;
    /** uv кадра в динамическом атласе: [minU, minV, maxU, maxV]; null = particleIcon из атласа блоков. */
    protected float[] uv;
    private double lastX;
    private double lastZ;

    protected WeatherParticle(World world, double x, double y, double z, float size) {
        super(world, x, y, z, 0.0, 0.0, 0.0);
        this.debugId = nextDebugId++ % DEBUG_CAPACITY;
        this.traceSpawnTick = debugTick;
        this.tracePlayerX = ClientCamera.x;
        this.tracePlayerZ = ClientCamera.z;
        this.traceStartX = x;
        this.traceStartY = y;
        this.traceStartZ = z;
        DEBUG_ID[this.debugId] = this.debugId;
        DEBUG_TYPE[this.debugId] = getClass().getSimpleName();
        DEBUG_START_X[this.debugId] = x;
        DEBUG_START_Y[this.debugId] = y;
        DEBUG_START_Z[this.debugId] = z;
        DEBUG_END_X[this.debugId] = x;
        DEBUG_END_Y[this.debugId] = y;
        DEBUG_END_Z[this.debugId] = z;
        DEBUG_ACTIVE[this.debugId] = true;
        this.noClip = true;
        this.particleScale = size;
        this.particleAlpha = 0.0f;
        this.biomeTemp = world.getBiomeGenForCoords((int) x, (int) z)
                .getFloatTemperature((int) x, (int) y, (int) z);
        ExtraWeather.particleCount++;
        switch (weatherKind()) {
            case RAIN: ExtraWeather.rainCount++; break;
            case SNOW: ExtraWeather.snowCount++; break;
            case SAND: ExtraWeather.sandCount++; break;
            case FOG: ExtraWeather.fogCount++; break;
            default: break;
        }
    }

    public void setRGB(float r, float g, float b) {
        this.particleRed = r;
        this.particleGreen = g;
        this.particleBlue = b;
    }

    public void setUv(float[] uv) {
        this.uv = uv;
    }

    /** true — текстура в атласе блоков (particleIcon), false — в динамическом атласе мода. */
    public boolean usesBlockAtlas() {
        return this.uv == null;
    }

    @Override
    public int getFXLayer() {
        return 1;
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;

        if (this.particleAge++ >= this.particleMaxAge) {
            this.setDead();
            return;
        }

        if (this.fadingOut) {
            this.particleAlpha -= 0.05f;
            if (this.particleAlpha <= 0.0f) {
                this.setDead();
                return;
            }
        } else if (this.particleAlpha < this.targetAlpha) {
            this.particleAlpha = Math.min(this.targetAlpha,
                    this.particleAlpha + this.targetAlpha / 20.0f);
        }

        this.lastX = this.posX;
        this.lastZ = this.posZ;
        this.posX += this.motionX;
        this.posY += this.motionY;
        this.posZ += this.motionZ;
        DEBUG_END_X[this.debugId] = this.posX;
        DEBUG_END_Y[this.debugId] = this.posY;
        DEBUG_END_Z[this.debugId] = this.posZ;

        // частица застряла в блоке по горизонтали — гасим
        if ((this.motionX != 0.0 || this.motionZ != 0.0)
                && this.posX == this.lastX && this.posZ == this.lastZ) {
            this.fadingOut = true;
        }

        if (this.particleAge % 10 == 0 && this.shouldFadeOnBiomeChange()) {
            float t = this.worldObj.getBiomeGenForCoords((int) this.posX, (int) this.posZ)
                    .getFloatTemperature((int) this.posX, (int) this.posY, (int) this.posZ);
            if (Math.abs(t - this.biomeTemp) > 0.4f) {
                this.fadingOut = true;
            }
        }

        fadeIfBeyondRadius();
    }

    /** Weather can cross biome borders; its source biome should not remove it. */
    protected boolean shouldFadeOnBiomeChange() {
        return true;
    }

    protected WeatherKind weatherKind() {
        return this instanceof FogMarker ? WeatherKind.FOG : WeatherKind.OTHER;
    }

    protected void fadeIfBeyondRadius() {
        double dx = this.posX - ClientCamera.x;
        double dz = this.posZ - ClientCamera.z;
        double radius = ModConfig.particleRadius;
        if (dx * dx + dz * dz > radius * radius) {
            if (despawnOutsideEmitter()) {
                this.setDead();
                return;
            }
            this.fadingOut = true;
        }
    }

    protected boolean despawnOutsideEmitter() {
        return false;
    }

    /** Fast second-stage cleanup for particles already marked for fading. */
    public boolean shouldCullAfterFade() {
        if (!this.fadingOut) return false;
        double dx = this.posX - ClientCamera.x;
        double dz = this.posZ - ClientCamera.z;
        double radius = ModConfig.particleRadius + 4.0;
        if (weatherKind() == WeatherKind.SAND) {
            radius = Math.max(96.0, ModConfig.particleRadius * 4.0) + 4.0;
        }
        return dx * dx + dz * dz > radius * radius;
    }

    public boolean isDenseFogParticle() {
        return weatherKind() == WeatherKind.FOG || weatherKind() == WeatherKind.SAND;
    }

    public int particleAgeValue() {
        return this.particleAge;
    }

    @Override
    public void setDead() {
        if (this.isDead) return;
        super.setDead();
        DEBUG_ACTIVE[this.debugId] = false;
        ParticleTraceDatabase.record(this.debugId, getClass().getSimpleName(),
                this.traceSpawnTick, debugTick, this.tracePlayerX, this.tracePlayerZ,
                this.traceStartX, this.traceStartY, this.traceStartZ,
                this.posX, this.posY, this.posZ);
        ExtraWeather.particleCount--;
        switch (weatherKind()) {
            case RAIN: ExtraWeather.rainCount--; break;
            case SNOW: ExtraWeather.snowCount--; break;
            case SAND: ExtraWeather.sandCount--; break;
            case FOG: ExtraWeather.fogCount--; break;
            default: break;
        }
    }

    public static void setDebugTick(long tick) {
        debugTick = tick;
    }

    /** Bounded diagnostic sample: id, start position, current end position and displacement. */
    public static String debugSnapshot(int limit) {
        StringBuilder out = new StringBuilder();
        int written = 0;
        for (int i = 0; i < DEBUG_CAPACITY && written < limit; i++) {
            if (!DEBUG_ACTIVE[i]) continue;
            double dx = DEBUG_END_X[i] - DEBUG_START_X[i];
            double dy = DEBUG_END_Y[i] - DEBUG_START_Y[i];
            double dz = DEBUG_END_Z[i] - DEBUG_START_Z[i];
            out.append(" type=").append(DEBUG_TYPE[i]).append(" id=").append(DEBUG_ID[i])
                    .append(" start=(").append(round(DEBUG_START_X[i])).append(',')
                    .append(round(DEBUG_START_Y[i])).append(',')
                    .append(round(DEBUG_START_Z[i])).append(')')
                    .append(" end=(").append(round(DEBUG_END_X[i])).append(',')
                    .append(round(DEBUG_END_Y[i])).append(',')
                    .append(round(DEBUG_END_Z[i])).append(')')
                    .append(" delta=(").append(round(dx)).append(',')
                    .append(round(dy)).append(',').append(round(dz)).append(')');
            written++;
        }
        return out.toString();
    }

    private static String round(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    protected float cameraDistance() {
        double dx = this.posX - ClientCamera.x;
        double dy = this.posY - ClientCamera.y;
        double dz = this.posZ - ClientCamera.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    protected float distanceFactor(float nearDistance, float farDistance) {
        if (farDistance <= nearDistance) return 1.0f;
        return clamp01((cameraDistance() - nearDistance) / (farDistance - nearDistance));
    }

    protected float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    protected float lerp(float a, float b, float t) {
        return a + (b - a) * clamp01(t);
    }

    protected int lightX() {
        return MathHelper.floor_double(this.posX);
    }

    protected int lightY() {
        return MathHelper.floor_double(this.posY + 0.1);
    }

    protected int lightZ() {
        return MathHelper.floor_double(this.posZ);
    }

    protected boolean useWorldLighting() {
        return true;
    }

    protected float ambientBrightness() {
        if (!useWorldLighting() || this.worldObj == null) {
            return 1.0f;
        }
        int x = lightX();
        int y = lightY();
        int z = lightZ();
        if (!this.worldObj.blockExists(x, y, z)) {
            return 1.0f;
        }
        float blockLight = this.worldObj.getLightBrightness(x, y, z);
        return 0.35f + blockLight * 0.65f;
    }

    @Override
    public float getBrightness(float partialTicks) {
        if (!useWorldLighting() || this.worldObj == null) {
            return super.getBrightness(partialTicks);
        }
        int x = lightX();
        int y = lightY();
        int z = lightZ();
        if (!this.worldObj.blockExists(x, y, z)) {
            return super.getBrightness(partialTicks);
        }
        return this.worldObj.getLightBrightness(x, y, z);
    }

    @Override
    public int getBrightnessForRender(float partialTicks) {
        if (!useWorldLighting() || this.worldObj == null) {
            return super.getBrightnessForRender(partialTicks);
        }
        int x = lightX();
        int y = lightY();
        int z = lightZ();
        if (!this.worldObj.blockExists(x, y, z)) {
            return super.getBrightnessForRender(partialTicks);
        }
        return this.worldObj.getLightBrightnessForSkyBlocks(x, y, z, 0);
    }

    // ==== рендер-примитивы (particleIcon из атласа блоков) ====

    protected double relX(float partialTicks) {
        return this.prevPosX + (this.posX - this.prevPosX) * partialTicks - interpPosX;
    }

    protected double relY(float partialTicks) {
        return this.prevPosY + (this.posY - this.prevPosY) * partialTicks - interpPosY;
    }

    protected double relZ(float partialTicks) {
        return this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - interpPosZ;
    }

    protected void color(Tessellator tes) {
        float ambient = ambientBrightness();
        tes.setColorRGBA_F(this.particleRed * ambient,
                this.particleGreen * ambient,
                this.particleBlue * ambient,
                this.particleAlpha);
        tes.setBrightness(this.getBrightnessForRender(0.0f));
    }

    /**
     * Квад, ориентированный вдоль мирового вектора направления (полоса дождя).
     * Подход как в проверенном WeatherParticle из DarkrootGarden.
     */
    protected void renderStreak(Tessellator tes, float partialTicks,
            float dirX, float dirY, float dirZ, float halfWidth, float halfHeight) {
        float x = (float) relX(partialTicks);
        float y = (float) relY(partialTicks);
        float z = (float) relZ(partialTicks);
        float len = (float) Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        if (len < 0.0001f) len = 1.0f;
        dirX /= len; dirY /= len; dirZ /= len;

        float viewLen = (float) Math.sqrt(x * x + y * y + z * z);
        if (viewLen < 0.0001f) viewLen = 1.0f;
        float viewX = x / viewLen, viewY = y / viewLen, viewZ = z / viewLen;
        float rightX = dirY * viewZ - dirZ * viewY;
        float rightY = dirZ * viewX - dirX * viewZ;
        float rightZ = dirX * viewY - dirY * viewX;
        float rightLen = (float) Math.sqrt(rightX * rightX + rightY * rightY + rightZ * rightZ);
        if (rightLen < 0.0001f) rightLen = 1.0f;
        rightX = rightX / rightLen * halfWidth;
        rightY = rightY / rightLen * halfWidth;
        rightZ = rightZ / rightLen * halfWidth;
        dirX *= halfHeight;
        dirY *= halfHeight;
        dirZ *= halfHeight;

        float minU = uMin(), maxU = uMax(), minV = vMin(), maxV = vMax();
        color(tes);
        tes.addVertexWithUV(x - rightX - dirX, y - rightY - dirY, z - rightZ - dirZ, maxU, minV);
        tes.addVertexWithUV(x - rightX + dirX, y - rightY + dirY, z - rightZ + dirZ, maxU, maxV);
        tes.addVertexWithUV(x + rightX + dirX, y + rightY + dirY, z + rightZ + dirZ, minU, maxV);
        tes.addVertexWithUV(x + rightX - dirX, y + rightY - dirY, z + rightZ - dirZ, minU, minV);
        tes.addVertexWithUV(x + rightX - dirX, y + rightY - dirY, z + rightZ - dirZ, minU, minV);
        tes.addVertexWithUV(x + rightX + dirX, y + rightY + dirY, z + rightZ + dirZ, minU, maxV);
        tes.addVertexWithUV(x - rightX + dirX, y - rightY + dirY, z - rightZ + dirZ, maxU, maxV);
        tes.addVertexWithUV(x - rightX - dirX, y - rightY - dirY, z - rightZ - dirZ, maxU, minV);
    }

    /** Обычный билборд с вращением в плоскости экрана (ванильная формула слоя 0). */
    protected void renderBillboard(Tessellator tes, float partialTicks,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY,
            float sizeX, float sizeY, float roll) {
        double cx = relX(partialTicks);
        double cy = relY(partialTicks);
        double cz = relZ(partialTicks);
        float cos = (float) Math.cos(roll);
        float sin = (float) Math.sin(roll);
        float minU = uMin(), maxU = uMax(), minV = vMin(), maxV = vMax();
        color(tes);
        iconCorner(tes, cx, cy, cz, rotX, rotXZ, rotZ, rotYZ, rotXY, sizeX, sizeY, -1, -1, cos, sin, minU, maxU, minV, maxV);
        iconCorner(tes, cx, cy, cz, rotX, rotXZ, rotZ, rotYZ, rotXY, sizeX, sizeY, -1, 1, cos, sin, minU, maxU, minV, maxV);
        iconCorner(tes, cx, cy, cz, rotX, rotXZ, rotZ, rotYZ, rotXY, sizeX, sizeY, 1, 1, cos, sin, minU, maxU, minV, maxV);
        iconCorner(tes, cx, cy, cz, rotX, rotXZ, rotZ, rotYZ, rotXY, sizeX, sizeY, 1, -1, cos, sin, minU, maxU, minV, maxV);
    }

    private void iconCorner(Tessellator tes, double cx, double cy, double cz,
            float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY,
            float sizeX, float sizeY, float p, float q, float cos, float sin,
            float minU, float maxU, float minV, float maxV) {
        float pr = p * cos - q * sin;
        float qr = p * sin + q * cos;
        float s = pr * sizeX;
        float t = qr * sizeY;
        float u = q > 0 ? maxU : minU;
        float v = p > 0 ? minV : maxV;
        tes.addVertexWithUV(
                cx + rotX * s + rotYZ * t,
                cy + rotXZ * t,
                cz + rotZ * s + rotXY * t,
                u, v);
    }

    /** Горизонтальный (плоский) квад с вращением вокруг Y, двусторонний. */
    protected void renderFlat(Tessellator tes, float partialTicks, float halfW, float halfH, float roll) {
        double cx = relX(partialTicks);
        double cy = relY(partialTicks);
        double cz = relZ(partialTicks);
        float cos = (float) Math.cos(roll);
        float sin = (float) Math.sin(roll);
        float minU = uMin(), maxU = uMax(), minV = vMin(), maxV = vMax();
        color(tes);
        flatCorner(tes, cx, cy, cz, halfW, halfH, -1, -1, cos, sin, minU, maxU, minV, maxV);
        flatCorner(tes, cx, cy, cz, halfW, halfH, -1, 1, cos, sin, minU, maxU, minV, maxV);
        flatCorner(tes, cx, cy, cz, halfW, halfH, 1, 1, cos, sin, minU, maxU, minV, maxV);
        flatCorner(tes, cx, cy, cz, halfW, halfH, 1, -1, cos, sin, minU, maxU, minV, maxV);
        flatCorner(tes, cx, cy, cz, halfW, halfH, 1, 1, cos, sin, minU, maxU, minV, maxV);
        flatCorner(tes, cx, cy, cz, halfW, halfH, 1, -1, cos, sin, minU, maxU, minV, maxV);
        flatCorner(tes, cx, cy, cz, halfW, halfH, -1, -1, cos, sin, minU, maxU, minV, maxV);
        flatCorner(tes, cx, cy, cz, halfW, halfH, -1, 1, cos, sin, minU, maxU, minV, maxV);
    }

    private void flatCorner(Tessellator tes, double cx, double cy, double cz,
            float halfW, float halfH, float p, float q, float cos, float sin,
            float minU, float maxU, float minV, float maxV) {
        float pr = p * cos - q * sin;
        float qr = p * sin + q * cos;
        float u = q > 0 ? maxU : minU;
        float v = p > 0 ? minV : maxV;
        tes.addVertexWithUV(cx + pr * halfW, cy, cz + qr * halfH, u, v);
    }

    /** Вертикальный крест из двух квадр (перекати-пол). */
    protected void renderCross(Tessellator tes, float partialTicks, float halfW, float halfH, float roll) {
        double cx = relX(partialTicks);
        double cy = relY(partialTicks);
        double cz = relZ(partialTicks);
        float minU = uMin(), maxU = uMax(), minV = vMin(), maxV = vMax();
        color(tes);
        for (int i = 0; i < 2; i++) {
            float phi = roll + (float) (Math.PI / 2 * i);
            float dx = (float) Math.sin(phi);
            float dz = (float) Math.cos(phi);
            crossCorner(tes, cx, cy, cz, dx, dz, halfW, halfH, -1, -1, minU, maxU, minV, maxV);
            crossCorner(tes, cx, cy, cz, dx, dz, halfW, halfH, -1, 1, minU, maxU, minV, maxV);
            crossCorner(tes, cx, cy, cz, dx, dz, halfW, halfH, 1, 1, minU, maxU, minV, maxV);
            crossCorner(tes, cx, cy, cz, dx, dz, halfW, halfH, 1, -1, minU, maxU, minV, maxV);
        }
    }

    private void crossCorner(Tessellator tes, double cx, double cy, double cz,
            float dx, float dz, float halfW, float halfH, float p, float q,
            float minU, float maxU, float minV, float maxV) {
        float u = q > 0 ? maxU : minU;
        float v = p > 0 ? minV : maxV;
        tes.addVertexWithUV(cx + dx * q * halfW, cy + p * halfH, cz + dz * q * halfW, u, v);
    }

    protected float uMin() {
        if (this.uv != null) return this.uv[0];
        IIcon icon = this.particleIcon;
        return icon != null ? icon.getMinU() : 0f;
    }

    protected float uMax() {
        if (this.uv != null) return this.uv[2];
        IIcon icon = this.particleIcon;
        return icon != null ? icon.getMaxU() : 1f;
    }

    protected float vMin() {
        if (this.uv != null) return this.uv[1];
        IIcon icon = this.particleIcon;
        return icon != null ? icon.getMinV() : 0f;
    }

    protected float vMax() {
        if (this.uv != null) return this.uv[3];
        IIcon icon = this.particleIcon;
        return icon != null ? icon.getMaxV() : 1f;
    }

    /** Маркер для подсчёта туманных частиц. */
}
