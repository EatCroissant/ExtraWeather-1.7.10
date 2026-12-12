package com.garden.weather.client.debug;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Small append-only CSV database for completed weather particle paths.
 *
 * Debug tool only. It used to be on by default and appended every rain/snow
 * death (~3000 rows/s) from the client thread: the file grew past 1 GB and
 * each flush opened/closed it on the main thread (antivirus scans on close).
 * Now it is off on every start, writes on a background thread and stops at
 * {@link #MAX_BYTES}.
 *
 * Threads: {@link #record} runs on the particle worker, the rest on the main
 * thread; every public method is synchronized.
 */
@SideOnly(Side.CLIENT)
public final class ParticleTraceDatabase {
    private static final Logger LOG = LogManager.getLogger("ExtraWeather/Traces");
    private static final long BYTES_PER_MEGABYTE = 1024L * 1024L;
    private static final long MAX_BYTES = 64L * BYTES_PER_MEGABYTE;
    private static final String FILE_NAME = "particle-traces.csv";
    private static final String HEADER =
            "id,type,spawnTick,deathTick,playerX,playerZ,startX,startY,startZ,endX,endY,endZ";
    private static final char SEPARATOR = ',';
    /** CSV column indices, in {@link #HEADER} order. */
    private static final int COLUMNS = 12;
    private static final int COL_TYPE = 1, COL_SPAWN = 2, COL_DEATH = 3, COL_PLAYER_X = 4, COL_PLAYER_Z = 5,
            COL_START_X = 6, COL_START_Z = 8, COL_END_X = 9, COL_END_Z = 11;
    private static final String RAIN_TYPE = "RainFX";
    private static final String SNOW_TYPE = "SnowFX";
    private static final double FULL_TURN = Math.PI * 2.0;
    private static final String PROBABILITY_FORMAT = "%.4f";

    private final File file;
    private final ExecutorService writer;
    private final StringBuilder pending = new StringBuilder();
    private volatile boolean enabled;
    private int pendingRows;

    /** Opens the database in {@code directory}; tracing starts disabled every session. */
    public ParticleTraceDatabase(File directory) {
        if (!directory.exists() && !directory.mkdirs()) {
            LOG.warn("cannot create trace directory {}", directory.getAbsolutePath());
        }
        this.file = new File(directory, FILE_NAME);
        this.writer = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ExtraWeather trace writer");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
    }

    public boolean isEnabled() {
        return enabled;
    }

    public synchronized void record(int id, String type, long spawnTick, long deathTick,
            double playerX, double playerZ, double startX, double startY, double startZ,
            double endX, double endY, double endZ) {
        if (!enabled || !(RAIN_TYPE.equals(type) || SNOW_TYPE.equals(type))) return;
        pending.append(id).append(SEPARATOR).append(type).append(SEPARATOR)
                .append(spawnTick).append(SEPARATOR).append(deathTick).append(SEPARATOR)
                .append(playerX).append(SEPARATOR).append(playerZ).append(SEPARATOR)
                .append(startX).append(SEPARATOR).append(startY).append(SEPARATOR)
                .append(startZ).append(SEPARATOR).append(endX).append(SEPARATOR)
                .append(endY).append(SEPARATOR).append(endZ).append('\n');
        pendingRows++;
    }

    /** Hands buffered rows to the writer thread, outside the hot particle path. */
    public synchronized void flush() {
        if (pendingRows == 0) return;
        final String rows = pending.toString();
        pending.setLength(0);
        pendingRows = 0;
        writer.execute(() -> write(rows));
    }

    public synchronized String get(String key) {
        if ("file".equals(key)) return file.getAbsolutePath();
        if ("enabled".equals(key)) return Boolean.toString(enabled);
        if ("rows".equals(key)) return Long.toString(rowCount());
        return "unknown key";
    }

    public synchronized String set(String key, String value) {
        if ("enabled".equals(key)) {
            enabled = Boolean.parseBoolean(value);
            if (!enabled) flush();
            return "enabled=" + enabled + " (this session only)";
        }
        return "unknown key";
    }

    public synchronized String calc(String operation, int bins) {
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
                String[] p = line.split(String.valueOf(SEPARATOR), -1);
                if (p.length != COLUMNS) continue;
                count++;
                if (RAIN_TYPE.equals(p[COL_TYPE])) rain++;
                else if (SNOW_TYPE.equals(p[COL_TYPE])) snow++;
                life += Long.parseLong(p[COL_DEATH]) - Long.parseLong(p[COL_SPAWN]);
                double px = Double.parseDouble(p[COL_PLAYER_X]);
                double pz = Double.parseDouble(p[COL_PLAYER_Z]);
                double sx = Double.parseDouble(p[COL_START_X]);
                double sz = Double.parseDouble(p[COL_START_Z]);
                driftX += Double.parseDouble(p[COL_END_X]) - sx;
                driftZ += Double.parseDouble(p[COL_END_Z]) - sz;
                double angle = Math.atan2(sz - pz, sx - px);
                int sector = (int) Math.floor((angle + Math.PI) / FULL_TURN * sectors.length);
                sectors[Math.min(sector, sectors.length - 1)]++;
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

    /** Writer thread. */
    private void write(String rows) {
        try {
            if (file.length() > MAX_BYTES) {
                if (enabled) {
                    enabled = false;
                    LOG.warn("trace database exceeded {} MB, tracing disabled: {}",
                            MAX_BYTES / BYTES_PER_MEGABYTE, file.getAbsolutePath());
                }
                return;
            }
            if (!file.exists()) {
                try (BufferedWriter out = new BufferedWriter(new FileWriter(file))) {
                    out.write(HEADER);
                    out.newLine();
                }
            }
            try (BufferedWriter out = new BufferedWriter(new FileWriter(file, true))) {
                out.write(rows);
            }
        } catch (IOException e) {
            LOG.warn("trace database flush failed: {}", e.getMessage());
        }
    }

    private static String distribution(long count, long[] sectors) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < sectors.length; i++) {
            if (i > 0) out.append(SEPARATOR);
            double probability = count == 0 ? 0.0 : (double) sectors[i] / count;
            out.append(String.format(Locale.ROOT, PROBABILITY_FORMAT, probability));
        }
        return out.append(']').toString();
    }

    private long rowCount() {
        if (!file.exists()) return 0;
        long count = 0;
        try (BufferedReader in = new BufferedReader(new FileReader(file))) {
            in.readLine();
            while (in.readLine() != null) count++;
        } catch (IOException ignored) {
            // A missing or locked file counts as empty.
        }
        return count;
    }
}
