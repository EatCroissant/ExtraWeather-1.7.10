package com.garden.weather.client.wind;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import java.util.Random;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Локальное поле ветра вокруг игрока: базовое направление медленно дрейфует,
 * поверх — сетка 8x8 ячеек по 16 блоков с плавно поворачивающимися отклонениями.
 * Все погодные частицы берут ветер отсюда: движение согласованное по области,
 * а не случайный знак в каждой частице. Снегу даёт вихри почти бесплатно —
 * соседние ячейки чуть по-разному повёрнуты и медленно меняются.
 */
@SideOnly(Side.CLIENT)
public final class WindField {
    private static final int CELL = 16;
    private static final int GRID = 8;
    private static final int RETARGET_TICKS = 60;
    /** предел отклонения ячейки от базового направления, рад */
    private static final float CELL_TURN = 0.35f;
    /** скорость доворота ячейки к цели за тик */
    private static final float CELL_EASE = 0.04f;
    /** скорость случайного блуждания базового направления за тик */
    private static final float BASE_DRIFT = 0.004f;

    private static final Random RAND = new Random();
    private static float baseAngle = RAND.nextFloat() * (float) Math.PI * 2;
    private static final float[][] cell = new float[GRID][GRID];
    private static final float[][] target = new float[GRID][GRID];
    private static int timer;
    private static int experimentMode;
    private static float experimentAngle;
    private static float experimentStrength = -1.0f;
    private static float spawnCompensation = 1.0f;

    static {
        retarget();
    }

    public static void tick() {
        baseAngle += (RAND.nextFloat() - 0.5f) * 2 * BASE_DRIFT;
        if (++timer >= RETARGET_TICKS) {
            timer = 0;
            retarget();
        }
        for (int i = 0; i < GRID; i++) {
            for (int j = 0; j < GRID; j++) {
                cell[i][j] += (target[i][j] - cell[i][j]) * CELL_EASE;
            }
        }
    }

    /** Ветер [x, z] в мировой точке; strength — модуль (gravity × windStrength). */
    public static float[] wind(double x, double z, float strength) {
        if (experimentMode == 1) {
            float s = experimentStrength >= 0.0f ? experimentStrength : strength;
            return new float[] {(float) Math.cos(experimentAngle) * s,
                    (float) Math.sin(experimentAngle) * s};
        }
        if (experimentMode == 2) {
            float s = experimentStrength >= 0.0f ? experimentStrength : strength;
            double dx = x - ClientCamera.x;
            double dz = z - ClientCamera.z;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len < 0.001) return new float[] {0.0f, 0.0f};
            return new float[] {(float) (-dz / len * s), (float) (dx / len * s)};
        }
        if (experimentMode == 3) {
            float s = experimentStrength >= 0.0f ? experimentStrength : strength;
            float wave = (float) Math.sin(
                    (x * Math.cos(experimentAngle) + z * Math.sin(experimentAngle)) * 0.06);
            return new float[] { (float) Math.cos(experimentAngle) * wave * s,
                    (float) Math.sin(experimentAngle) * wave * s};
        }
        int i = ((int) Math.floor(x / CELL)) & (GRID - 1);
        int j = ((int) Math.floor(z / CELL)) & (GRID - 1);
        float a = baseAngle + cell[i][j];
        return new float[] {
                (float) Math.cos(a) * strength,
                (float) Math.sin(a) * strength};
    }

    public static void setNatural() {
        experimentMode = 0;
        experimentStrength = -1.0f;
    }

    public static void setDirect(float degrees, float strength) {
        experimentMode = 1;
        experimentAngle = (float) Math.toRadians(degrees);
        experimentStrength = Math.max(0.0f, strength);
    }

    public static void setVortex(float strength) {
        experimentMode = 2;
        experimentStrength = Math.max(0.0f, strength);
    }

    public static void setPressure(float degrees, float strength) {
        experimentMode = 3;
        experimentAngle = (float) Math.toRadians(degrees);
        experimentStrength = Math.max(0.0f, strength);
    }

    public static String experimentDescription() {
        String mode = experimentMode == 1 ? "direct" : experimentMode == 2 ? "vortex"
                : experimentMode == 3 ? "pressure" : "natural";
        return "mode=" + mode + " angleDeg=" + Math.toDegrees(experimentAngle)
                + " strength=" + experimentStrength + " lead=" + spawnCompensation;
    }

    public static void setSpawnCompensation(float value) {
        spawnCompensation = Math.max(0.0f, Math.min(4.0f, value));
    }

    public static float spawnCompensation() {
        return spawnCompensation;
    }

    private static void retarget() {
        for (int i = 0; i < GRID; i++) {
            for (int j = 0; j < GRID; j++) {
                target[i][j] = (RAND.nextFloat() * 2 - 1) * CELL_TURN;
            }
        }
    }

    private WindField() {}
}
