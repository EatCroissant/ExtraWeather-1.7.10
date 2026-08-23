package com.garden.weather.client.debug;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Locale;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Small append-only CSV database for completed weather particle paths. */
@SideOnly(Side.CLIENT)
public final class ParticleTraceDatabase {
    private static final String HEADER =
            "id,type,spawnTick,deathTick,playerX,playerZ,startX,startY,startZ,endX,endY,endZ";
    private static File file;
    private static File stateFile;
    private static boolean enabled = true;
    private static final StringBuilder pending = new StringBuilder();
    private static int pendingRows;

    public static synchronized void open(File directory) {
        if (!directory.exists()) directory.mkdirs();
        file = new File(directory, "particle-traces.csv");
        stateFile = new File(directory, "particle-traces.state");
        readState();
        if (!file.exists()) {
            try (BufferedWriter out = new BufferedWriter(new FileWriter(file))) {
                out.write(HEADER);
                out.newLine();
            } catch (IOException e) {
                System.err.println("[ExtraWeather] trace database open failed: " + e.getMessage());
                enabled = false;
            }
        }
    }

    public static synchronized void record(int id, String type, long spawnTick, long deathTick,
            double playerX, double playerZ, double startX, double startY, double startZ,
            double endX, double endY, double endZ) {
        if (!enabled || file == null || !("RainFX".equals(type) || "SnowFX".equals(type))) return;
        pending.append(id).append(',').append(type).append(',')
                .append(spawnTick).append(',').append(deathTick).append(',')
                .append(number(playerX)).append(',').append(number(playerZ)).append(',')
                .append(number(startX)).append(',').append(number(startY)).append(',')
                .append(number(startZ)).append(',').append(number(endX)).append(',')
                .append(number(endY)).append(',').append(number(endZ)).append('\n');
        pendingRows++;
    }

    /** Flushes buffered rows outside the hot particle update path. */
    public static synchronized void flush() {
        if (pendingRows == 0 || file == null) return;
        try (BufferedWriter out = new BufferedWriter(new FileWriter(file, true))) {
            out.write(pending.toString());
            pending.setLength(0);
            pendingRows = 0;
        } catch (IOException e) {
            System.err.println("[ExtraWeather] trace database flush failed: " + e.getMessage());
        }
    }

    public static synchronized String get(String key) {
        if ("file".equals(key)) return file == null ? "closed" : file.getAbsolutePath();
        if ("enabled".equals(key)) return Boolean.toString(enabled);
        if ("rows".equals(key)) return Long.toString(rowCount());
        return "unknown key";
    }

    public static synchronized String set(String key, String value) {
        if ("enabled".equals(key)) {
            enabled = Boolean.parseBoolean(value);
            if (!enabled) flush();
            writeState();
            return "enabled=" + enabled;
        }
        return "unknown key";
    }

    public static synchronized String calc(String operation, int bins) {
        if (file == null) return "database closed";
        long count = 0;
        long rain = 0;
        long snow = 0;
        double life = 0.0;
        double driftX = 0.0;
        double driftZ = 0.0;
        long[] sectors = new long[Math.max(1, bins)];
        try (BufferedReader in = new BufferedReader(new FileReader(file))) {
            String line;
            in.readLine();
            while ((line = in.readLine()) != null) {
                String[] p = line.split(",", -1);
                if (p.length != 12) continue;
                count++;
                if ("RainFX".equals(p[1])) rain++; else if ("SnowFX".equals(p[1])) snow++;
                life += Long.parseLong(p[3]) - Long.parseLong(p[2]);
                double px = Double.parseDouble(p[4]);
                double pz = Double.parseDouble(p[5]);
                double sx = Double.parseDouble(p[6]);
                double sz = Double.parseDouble(p[8]);
                driftX += Double.parseDouble(p[9]) - sx;
                driftZ += Double.parseDouble(p[11]) - sz;
                double angle = Math.atan2(sz - pz, sx - px);
                int sector = (int) Math.floor((angle + Math.PI) / (Math.PI * 2.0) * sectors.length);
                if (sector == sectors.length) sector = sectors.length - 1;
                sectors[sector]++;
            }
        } catch (IOException | RuntimeException e) {
            return "calc failed: " + e.getMessage();
        }
        if ("distribution".equals(operation)) return distribution(count, sectors);
        if (count == 0) return "count=0";
        return String.format(Locale.ROOT,
                "count=%d rain=%d snow=%d meanLife=%.2f meanDrift=(%.3f,%.3f) sectors=%s",
                count, rain, snow, life / count, driftX / count, driftZ / count,
                distribution(count, sectors));
    }

    private static String distribution(long count, long[] sectors) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < sectors.length; i++) {
            if (i > 0) out.append(',');
            double probability = count == 0 ? 0.0 : (double) sectors[i] / count;
            out.append(String.format(Locale.ROOT, "%.4f", probability));
        }
        return out.append(']').toString();
    }

    private static long rowCount() {
        if (file == null || !file.exists()) return 0;
        long count = 0;
        try (BufferedReader in = new BufferedReader(new FileReader(file))) {
            in.readLine();
            while (in.readLine() != null) count++;
        } catch (IOException ignored) {
        }
        return count;
    }

    private static void writeState() {
        if (stateFile == null) return;
        try (BufferedWriter out = new BufferedWriter(new FileWriter(stateFile))) {
            out.write("enabled=" + enabled);
            out.newLine();
        } catch (IOException ignored) {
        }
    }

    private static void readState() {
        if (stateFile == null || !stateFile.exists()) return;
        try (BufferedReader in = new BufferedReader(new FileReader(stateFile))) {
            String line = in.readLine();
            if (line != null && line.startsWith("enabled=")) {
                enabled = Boolean.parseBoolean(line.substring("enabled=".length()));
            }
        } catch (IOException ignored) {
        }
    }

    private static String number(double value) {
        return Double.toString(value);
    }

    private ParticleTraceDatabase() {}
}
