package com.garden.weather.particle.system;

import com.garden.weather.client.camera.ClientCamera;
import com.garden.weather.client.wind.WindField;
import com.garden.weather.client.wind.WindVector;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.Particle;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Keeps dense sprites (fog, sand) from piling up into an opaque wall: the
 * area around the camera is split into four sectors relative to the wind,
 * and each sector keeps at most a fixed share of the particle budget. The
 * oldest and farthest particles go first.
 *
 * Cost: one pass over the live list every {@code DENSE_CULL_INTERVAL} ticks;
 * an overfull sector computes each score once and sorts a primitive array
 * instead of a comparator that recomputed two scores per comparison.
 */
@SideOnly(Side.CLIENT)
final class DenseRegionCuller {

    private static final int SECTORS = 4;
    /** Sector bits: down-wind half and right-hand half. */
    private static final int DOWNWIND_BIT = 1;
    private static final int RIGHT_BIT = 2;
    /** Each sector keeps this share of maxParticleAmount, at least MIN_PER_SECTOR. */
    private static final int BUDGET_DIVISOR = 8;
    private static final int MIN_PER_SECTOR = 24;
    /** Only particles within this radius are counted; never less than MIN_RADIUS. */
    private static final double MIN_RADIUS = 16.0;
    /** Victim score = squared distance + age x this weight. */
    private static final double AGE_WEIGHT = 0.25;
    private static final double EPSILON = 1.0e-4;

    private final List<List<Particle>> sectors = new ArrayList<List<Particle>>(SECTORS);
    /** Score of each particle of the sector being culled, by index; reused. */
    private double[] scores = new double[MIN_PER_SECTOR];
    private double[] sortedScores = new double[MIN_PER_SECTOR];

    private final WeatherSettings settings;
    private final ClientCamera camera;
    private final WindField wind;
    private final WindVector windSample = new WindVector();

    DenseRegionCuller(WeatherSettings settings, ClientCamera camera, WindField wind) {
        this.settings = settings;
        this.camera = camera;
        this.wind = wind;
        for (int i = 0; i < SECTORS; i++) sectors.add(new ArrayList<Particle>());
    }

    void cull(List<Particle> particles) {
        for (List<Particle> sector : sectors) sector.clear();
        WindAxes axes = windAxes();
        double radiusSq = radiusSq();
        for (Particle particle : particles) {
            if (particle.isDead() || !particle.kind().isDense()) continue;
            double dx = particle.x() - camera.x();
            double dz = particle.z() - camera.z();
            if (dx * dx + dz * dz > radiusSq) continue;
            sectors.get(axes.sector(dx, dz)).add(particle);
        }
        int keep = Math.max(MIN_PER_SECTOR, settings.maxParticleAmount() / BUDGET_DIVISOR);
        for (List<Particle> sector : sectors) {
            int excess = sector.size() - keep;
            if (excess > 0) killWorst(sector, excess);
        }
    }

    /** Kills the {@code excess} particles with the highest score. */
    private void killWorst(List<Particle> sector, int excess) {
        int size = sector.size();
        if (scores.length < size) {
            scores = new double[size];
            sortedScores = new double[size];
        }
        for (int i = 0; i < size; i++) scores[i] = score(sector.get(i));
        System.arraycopy(scores, 0, sortedScores, 0, size);
        Arrays.sort(sortedScores, 0, size);
        // Everything above the threshold dies; ties at it die until the quota is met.
        double threshold = sortedScores[size - excess];
        int killed = 0;
        for (int i = 0; i < size; i++) {
            if (scores[i] > threshold) {
                sector.get(i).kill();
                killed++;
            }
        }
        for (int i = 0; i < size && killed < excess; i++) {
            if (scores[i] == threshold) {
                sector.get(i).kill();
                killed++;
            }
        }
    }

    /** Dense particles per sector, for the debug probe. */
    String describeSectors(List<Particle> particles) {
        int[] counts = new int[SECTORS];
        WindAxes axes = windAxes();
        double radiusSq = radiusSq();
        for (Particle particle : particles) {
            if (!particle.kind().isDense()) continue;
            double dx = particle.x() - camera.x();
            double dz = particle.z() - camera.z();
            if (dx * dx + dz * dz <= radiusSq) counts[axes.sector(dx, dz)]++;
        }
        return "[upwind-left=" + counts[0] + ",downwind-left=" + counts[DOWNWIND_BIT]
                + ",upwind-right=" + counts[RIGHT_BIT] + ",downwind-right=" + counts[DOWNWIND_BIT | RIGHT_BIT] + "]";
    }

    private double radiusSq() {
        double radius = Math.max(MIN_RADIUS, settings.particleRadius());
        return radius * radius;
    }

    private double score(Particle particle) {
        double dx = particle.x() - camera.x();
        double dz = particle.z() - camera.z();
        return dx * dx + dz * dz + particle.age() * AGE_WEIGHT;
    }

    private WindAxes windAxes() {
        return new WindAxes(wind.sample(camera.x(), camera.z(),
                (float) (settings.sand().windStrength() * settings.sand().windMultiplier()), windSample));
    }

    /** Sand wind direction at the camera and its right-hand perpendicular. */
    private static final class WindAxes {
        final double dirX, dirZ, sideX, sideZ;

        WindAxes(WindVector wind) {
            double length = wind.length();
            dirX = length > EPSILON ? wind.x() / length : 1.0;
            dirZ = length > EPSILON ? wind.z() / length : 0.0;
            sideX = -dirZ;
            sideZ = dirX;
        }

        int sector(double dx, double dz) {
            int downwind = dx * dirX + dz * dirZ >= 0.0 ? DOWNWIND_BIT : 0;
            int right = dx * sideX + dz * sideZ >= 0.0 ? RIGHT_BIT : 0;
            return downwind | right;
        }
    }
}
